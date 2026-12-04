/**
 * Backend (admin) asset build for HashtagCMS Java.
 * Mirrors the PHP hashtagcms webpack pipeline: Vue 3 single-file components +
 * Tailwind v4, with the actual admin UI coming from @hashtagcms/admin-ui-kit
 * (+ @hashtagcms/admin-sdk). Source lives in src/main/resources/assets/be/<theme>,
 * built output is written into src/main/resources/static/assets/be/<theme> so it is
 * packaged in the jar and served at {context}/assets/be/<theme>/...
 */
const path = require('path');
const fs = require('fs');
const MiniCssExtractPlugin = require('mini-css-extract-plugin');
const CopyWebpackPlugin = require('copy-webpack-plugin');
const { VueLoaderPlugin } = require('vue-loader');
const autoprefixer = require('autoprefixer');
const cssnano = require('cssnano');
const CaseSensitivePathsPlugin = require('case-sensitive-paths-webpack-plugin');

const RESOURCE_DIR = 'src/main/resources/assets/be';
const TARGET_DIR = 'src/main/resources/static/assets/be';

// Resolve @hashtagcms/admin-ui-kit install path dynamically
let ADMIN_UI_KIT_PATH = '';
try {
    const mainExportPath = require.resolve('@hashtagcms/admin-ui-kit');
    ADMIN_UI_KIT_PATH = path.resolve(path.dirname(mainExportPath), '..');
} catch (e) {
    console.warn('HashtagCms: @hashtagcms/admin-ui-kit not found or could not be resolved.');
}

const SASS_INCLUDE_PATHS = [
    path.resolve(__dirname, 'node_modules'),
    ADMIN_UI_KIT_PATH
];

// Tailwind v4 scans these for class usage (Thymeleaf templates + JS)
const TAILWIND_CONTENT_PATHS = [
    './src/main/resources/assets/**/*.js',
    './src/main/resources/templates/**/*.html'
];

function makeArrays(themes, resourceDir, targetDir) {
    let entries = {};
    let copies = [];
    for (const current of themes) {
        const theme = current.theme.source;
        for (const node of current.assets) {
            switch (node.type) {
                case 'js':
                case 'css':
                    entries[`${targetDir}/${theme}/${node.target}`] = `./${resourceDir}/${theme}/${node.source}`;
                    break;
                case 'copy': {
                    const src = node.absolute ? node.source : path.resolve(resourceDir, theme, node.source);
                    if (fs.existsSync(src)) {
                        copies.push({ from: src, to: `${targetDir}/${theme}/${node.target}`, noErrorOnMissing: true });
                    }
                    break;
                }
            }
        }
    }
    return { entries, copies };
}

const themesForBackend = [
    {
        theme: { source: 'modern', type: 'theme' },
        assets: [
            { source: 'js/app.js', target: 'js/app', type: 'js' },
            { source: 'js/dashboard.js', target: 'js/dashboard', type: 'js' },
            { source: 'js/error-handler.js', target: 'js/error-handler', type: 'js' },
            { source: 'js/editor.js', target: 'js/editor', type: 'js' },
            { source: 'sass/app.scss', target: 'css/app', type: 'css' },
            { source: 'img', target: 'img', type: 'copy' },
            // vendors (e.g. tinymce) shipped by the admin-ui-kit dist
            { source: path.join(ADMIN_UI_KIT_PATH, 'dist/modern/js/vendors'), target: 'js/vendors', type: 'copy', absolute: true }
        ]
    }
];

const built = makeArrays(themesForBackend, RESOURCE_DIR, TARGET_DIR);

console.log('Building HashtagCMS Java admin assets (be/modern)...');

module.exports = {
    stats: { all: false, errors: true, errorDetails: true },
    mode: 'development',
    entry: built.entries,
    output: {
        filename: '[name].js',
        path: path.resolve(__dirname),
        publicPath: 'auto'
    },
    module: {
        rules: [
            { test: /\.vue$/, loader: 'vue-loader' },
            { test: /\.js$/, exclude: /node_modules/, use: 'babel-loader' },
            {
                test: /\.css$/i,
                use: [
                    MiniCssExtractPlugin.loader,
                    { loader: 'css-loader', options: { url: false, importLoaders: 1 } },
                    {
                        loader: 'postcss-loader',
                        options: {
                            postcssOptions: {
                                plugins: [
                                    require('@tailwindcss/postcss')({ content: TAILWIND_CONTENT_PATHS }),
                                    autoprefixer(),
                                    ...(process.env.NODE_ENV === 'production' ? [cssnano()] : [])
                                ]
                            }
                        }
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
                        options: {
                            postcssOptions: {
                                plugins: [
                                    require('@tailwindcss/postcss')({ content: TAILWIND_CONTENT_PATHS }),
                                    autoprefixer(),
                                    ...(process.env.NODE_ENV === 'production' ? [cssnano()] : [])
                                ]
                            }
                        }
                    },
                    { loader: 'sass-loader', options: { sassOptions: { includePaths: SASS_INCLUDE_PATHS } } }
                ]
            }
        ]
    },
    plugins: [
        new CaseSensitivePathsPlugin(),
        new VueLoaderPlugin(),
        new MiniCssExtractPlugin({ filename: '[name].css' }),
        new CopyWebpackPlugin({ patterns: built.copies })
    ],
    resolve: {
        alias: {
            vue: path.resolve(__dirname, 'node_modules/vue/dist/vue.esm-bundler.js'),
            '@hashtagcms/admin-ui-kit/helpers': path.resolve(ADMIN_UI_KIT_PATH, 'helpers/index.js'),
            '@hashtagcms/admin-ui-kit/themes/modern': path.resolve(ADMIN_UI_KIT_PATH, 'themes/modern'),
            '@hashtagcms/helpers': path.resolve(ADMIN_UI_KIT_PATH, 'helpers')
        },
        extensions: ['.js', '.vue'],
        symlinks: true,
        modules: [
            path.resolve(__dirname, 'node_modules'),
            path.resolve(ADMIN_UI_KIT_PATH, 'node_modules')
        ]
    }
};
