/**
 * Frontend (fe) asset build for HashtagCMS Java.
 * Builds EVERY theme folder found under src/main/resources/assets/fe/<theme> (no theme
 * name is written here): each one's output goes to src/main/resources/static/assets/fe/<theme>,
 * is packaged in the jar and served at {context}/assets/fe/<theme>/... The folder name is
 * the theme's "directory" in the themes table. Build one theme with THEME=<name> or
 * --env theme=<name>. A theme can list its assets itself in webpack.themes.json.
 * Tailwind scans each theme's own templates (templates/views/fe/<theme>), plus any @source lines in its CSS.
 */
const path = require('path');
const fs = require('fs');
const MiniCssExtractPlugin = require('mini-css-extract-plugin');
const CopyWebpackPlugin = require('copy-webpack-plugin');
const autoprefixer = require('autoprefixer');
const cssnano = require('cssnano');
const CaseSensitivePathsPlugin = require('case-sensitive-paths-webpack-plugin');

const RESOURCE_DIR = 'src/main/resources/assets/fe';
const TARGET_DIR = 'src/main/resources/static/assets/fe';
const TEMPLATES_DIR = 'src/main/resources/templates/views/fe';

/**
 * A CSS entry still makes webpack write an empty JS file next to the CSS (css/app.js).
 * Drop those, so a theme's css/ folder holds only its stylesheets.
 */
class DropCssEntryScripts {
    constructor(cssEntryNames) {
        this.cssEntryNames = new Set(cssEntryNames);
    }
    apply(compiler) {
        compiler.hooks.thisCompilation.tap('DropCssEntryScripts', compilation => {
            compilation.hooks.processAssets.tap(
                { name: 'DropCssEntryScripts', stage: compilation.PROCESS_ASSETS_STAGE_OPTIMIZE_TRANSFER },
                () => {
                    for (const name of this.cssEntryNames) {
                        if (compilation.getAsset(`${name}.js`)) compilation.deleteAsset(`${name}.js`);
                    }
                }
            );
        });
    }
}

/**
 * Standard asset resolver for auto-discovered themes.
 */
function getThemeAssets(resourceDir, themeName) {
    const themePath = path.resolve(__dirname, resourceDir, themeName);
    const assets = [];

    // 1. JS entries
    const jsDir = path.join(themePath, 'js');
    if (fs.existsSync(jsDir)) {
        if (fs.existsSync(path.join(jsDir, 'app.js'))) {
            assets.push({ source: 'js/app.js', target: 'js/app', type: 'js' });
        } else if (fs.existsSync(path.join(jsDir, 'main.js'))) {
            assets.push({ source: 'js/main.js', target: 'js/main', type: 'js' });
        } else if (fs.existsSync(path.join(jsDir, 'index.js'))) {
            assets.push({ source: 'js/index.js', target: 'js/index', type: 'js' });
        } else {
            const jsFiles = fs.readdirSync(jsDir).filter(f => f.endsWith('.js'));
            for (const f of jsFiles) {
                const targetName = f.replace(/\.js$/, '');
                assets.push({ source: `js/${f}`, target: `js/${targetName}`, type: 'js' });
            }
        }
    }

    // 2. SASS/CSS entries
    const sassDir = path.join(themePath, 'sass');
    const cssDir = path.join(themePath, 'css');
    if (fs.existsSync(sassDir)) {
        if (fs.existsSync(path.join(sassDir, 'app.scss'))) {
            assets.push({ source: 'sass/app.scss', target: 'css/app', type: 'css' });
        } else if (fs.existsSync(path.join(sassDir, 'style.scss'))) {
            assets.push({ source: 'sass/style.scss', target: 'css/style', type: 'css' });
        } else if (fs.existsSync(path.join(sassDir, 'main.scss'))) {
            assets.push({ source: 'sass/main.scss', target: 'css/main', type: 'css' });
        } else {
            const scssFiles = fs.readdirSync(sassDir).filter(f => (f.endsWith('.scss') || f.endsWith('.sass')) && !f.startsWith('_'));
            for (const f of scssFiles) {
                const targetName = f.replace(/\.s[ac]ss$/, '');
                assets.push({ source: `sass/${f}`, target: `css/${targetName}`, type: 'css' });
            }
        }
    } else if (fs.existsSync(cssDir)) {
        if (fs.existsSync(path.join(cssDir, 'app.css'))) {
            assets.push({ source: 'css/app.css', target: 'css/app', type: 'css' });
        } else if (fs.existsSync(path.join(cssDir, 'style.css'))) {
            assets.push({ source: 'css/style.css', target: 'css/style', type: 'css' });
        } else {
            const cssFiles = fs.readdirSync(cssDir).filter(f => f.endsWith('.css'));
            for (const f of cssFiles) {
                const targetName = f.replace(/\.css$/, '');
                assets.push({ source: `css/${f}`, target: `css/${targetName}`, type: 'css' });
            }
        }
    }

    // 3. Copy assets (images and fonts)
    if (fs.existsSync(path.join(themePath, 'img'))) {
        assets.push({ source: 'img', target: 'img', type: 'copy' });
    }
    if (fs.existsSync(path.join(themePath, 'fonts'))) {
        assets.push({ source: 'fonts', target: 'fonts', type: 'copy' });
    }

    return assets;
}

/**
 * Transforms themes config into webpack entry points and copy patterns.
 */
function makeArrays(themes, resourceDir, targetDir) {
    let entries = {};
    let copies = [];
    let cssEntries = [];
    for (let i = 0; i < themes.length; i++) {
        const current = themes[i];
        const theme = current.theme.source;
        const assets = current.assets || [];

        for (let k = 0; k < assets.length; k++) {
            const currentKeyNode = assets[k];
            const type = currentKeyNode.type;

            switch (type) {
                case 'js':
                case 'css':
                    entries[`${targetDir}/${theme}/${currentKeyNode.target}`] = `./${resourceDir}/${theme}/${currentKeyNode.source}`;
                    if (type === 'css') cssEntries.push(`${targetDir}/${theme}/${currentKeyNode.target}`);
                    break;
                case 'copy':
                    let sourcePath = '';
                    if (currentKeyNode.absolute) {
                        sourcePath = currentKeyNode.source;
                    } else if (currentKeyNode.source.startsWith('node_modules') || currentKeyNode.source.startsWith('~node_modules')) {
                        const cleanSource = currentKeyNode.source.replace(/^~/, '');
                        sourcePath = path.resolve(__dirname, cleanSource);
                    } else {
                        sourcePath = path.resolve(__dirname, resourceDir, theme, currentKeyNode.source);
                    }

                    if (fs.existsSync(sourcePath)) {
                        copies.push({
                            from: sourcePath,
                            to: `${targetDir}/${theme}/${currentKeyNode.target}`,
                            noErrorOnMissing: true
                        });
                    }
                    break;
            }
        }
    }
    return { entries, copies, cssEntries };
}

/**
 * Auto-discover theme directories inside resourceDir.
 */
function discoverThemes(resourceDir) {
    const fullPath = path.resolve(__dirname, resourceDir);
    if (!fs.existsSync(fullPath)) return [];
    return fs.readdirSync(fullPath, { withFileTypes: true })
        .filter(dirent => dirent.isDirectory() && !dirent.name.startsWith('.'))
        .map(dirent => dirent.name);
}

function resolveConfig(env = {}, argv = {}) {
    // No theme is named here: themes come from a manifest (optional) and from the folders found.
    const themesForFrontend = [];

    // Themes that list their own assets (matches PHP HashtagCMS parity)
    const manifestPaths = [
        path.resolve(__dirname, 'config/webpack.themes.json'),
        path.resolve(__dirname, 'webpack.themes.json')
    ];
    for (const manifestPath of manifestPaths) {
        if (fs.existsSync(manifestPath)) {
            try {
                const extraThemes = JSON.parse(fs.readFileSync(manifestPath, 'utf8'));
                if (Array.isArray(extraThemes)) {
                    extraThemes.forEach(t => {
                        if (!themesForFrontend.some(existing => existing.theme && existing.theme.source === t.theme.source)) {
                            themesForFrontend.push(t);
                        }
                    });
                }
            } catch (e) {
                console.warn(`HashtagCms: Error reading theme manifest at ${manifestPath}:`, e.message);
            }
        }
    }

    // Auto-discover all theme folders present under RESOURCE_DIR
    const discoveredDirs = discoverThemes(RESOURCE_DIR);
    for (const dir of discoveredDirs) {
        if (!themesForFrontend.some(existing => existing.theme && existing.theme.source === dir)) {
            const assets = getThemeAssets(RESOURCE_DIR, dir);
            if (assets.length > 0) {
                themesForFrontend.push({
                    theme: { source: dir, type: 'theme' },
                    assets: assets
                });
            }
        }
    }

    // Support single theme build via THEME=<themeName> or --env theme=<themeName>
    const targetTheme = (env && env.theme) || process.env.THEME;
    let activeThemes = themesForFrontend;
    if (targetTheme && targetTheme !== 'all') {
        const filtered = themesForFrontend.filter(t => t.theme && t.theme.source === targetTheme);
        if (filtered.length > 0) {
            activeThemes = filtered;
        } else {
            console.warn(`HashtagCms: Target theme "${targetTheme}" not found. Available themes:`, themesForFrontend.map(t => t.theme.source));
        }
    }

    const themeNames = activeThemes.map(t => t.theme.source).join(', ');
    console.log(`Building HashtagCMS Java frontend assets for theme(s): [${themeNames}]`);

    const built = makeArrays(activeThemes, RESOURCE_DIR, TARGET_DIR);
    console.log('Build entries:', Object.keys(built.entries));

    const isProduction = (argv && argv.mode === 'production') || process.env.NODE_ENV === 'production';

    // Tailwind scans only the theme being built: its templates folder
    // (templates/views/fe/<theme>), found from the stylesheet's own path.
    const themePostcss = loaderContext => {
        const rel = path.relative(path.resolve(__dirname, RESOURCE_DIR), loaderContext.resourcePath);
        const theme = rel.split(path.sep)[0];
        return {
            plugins: [
                require('@tailwindcss/postcss')({ base: path.resolve(__dirname, TEMPLATES_DIR, theme) }),
                autoprefixer(),
                ...(isProduction ? [cssnano()] : [])
            ]
        };
    };

    const plugins = [
        new CaseSensitivePathsPlugin(),
        new MiniCssExtractPlugin({ filename: '[name].css' }),
        new DropCssEntryScripts(built.cssEntries)
    ];
    if (built.copies.length > 0) {
        plugins.push(new CopyWebpackPlugin({ patterns: built.copies }));
    }

    return {
        stats: { all: false, errors: true, errorDetails: true },
        mode: (argv && argv.mode) || 'development',
        entry: built.entries,
        output: {
            filename: '[name].js',
            path: path.resolve(__dirname),
            publicPath: 'auto'
        },
        module: {
            rules: [
                { test: /\.js$/, exclude: /node_modules/, use: 'babel-loader' },
                {
                    test: /\.css$/i,
                    use: [
                        MiniCssExtractPlugin.loader,
                        { loader: 'css-loader', options: { url: false, importLoaders: 1 } },
                        {
                            loader: 'postcss-loader',
                            options: { postcssOptions: themePostcss }
                        }
                    ]
                },
                {
                    test: /\.s[ac]ss$/i,
                    use: [
                        MiniCssExtractPlugin.loader,
                        { loader: 'css-loader', options: { url: false, importLoaders: 1 } },
                        {
                            loader: 'postcss-loader',
                            options: { postcssOptions: themePostcss }
                        },
                        {
                            loader: 'sass-loader',
                            options: {
                                sassOptions: {
                                    includePaths: [path.resolve(__dirname, 'node_modules')]
                                }
                            }
                        }
                    ]
                }
            ]
        },
        plugins: plugins,
        resolve: {
            extensions: ['.js'],
            modules: [path.resolve(__dirname, 'node_modules')]
        }
    };
}

module.exports = (env = {}, argv = {}) => resolveConfig(env, argv);
