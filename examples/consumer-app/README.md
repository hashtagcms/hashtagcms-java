# HashtagCMS — Example Consumer Application

This example demonstrates how a downstream consumer builds a Spring Boot 4 / Java 21 application
on top of the HashtagCMS libraries:

1. **Dependency Alignment**: Pulls `hashtagcms-admin`, `hashtagcms-api`, and `hashtagcms-frontend` without per-dependency version numbers. Because the example is built inside this repository, it takes the versions from the repository's parent POM (`<parent>hashtagcms-java</parent>`). Your own application imports `org.hashtagcms:hashtagcms-bom` in `<dependencyManagement>` instead (see the main README).
2. **Publish & Override**: Replaces the shipped `/country` admin controller with `CustomCountryController`, keeping the `/admin` route prefix via `@HashtagAdminController("countryController")`.
3. **Extend Eloquent Model**:
   - `Article` entity extends `CrudTimeProp`, inheriting `createdAt`, `updatedAt`, `deletedAt`, and reflective primary key lookup (`getPrimaryKey()`).
   - `ArticleWrapper` extends `EloquentWrapper<Article>` (`@EloquentModel`), declaring relations (`belongsTo("site", siteWrapper)`) and enabling soft deletes.
   - `ArticleAdminController` extends `BaseController<Article, Long>` mapping under `/admin/article`.
4. **Provider Swap**: Implements `CustomLoadDataProvider` (`LoadDataProvider` SPI) and configures it via `CustomProviderConfig`, demonstrating seamless replacement of shipped local/remote data providers.
5. **SPI TestKit**: Uses `hashtagcms-testkit` in tests (`<scope>test</scope>`) to mock CMS page responses (`FakeLoadDataProvider`) without external services.

## Running Tests

```bash
mvn test -pl examples/consumer-app
```
