# Contributing

Contributions are welcome.

Contributions are accepted via Pull Requests on [GitHub](https://github.com/hashtagcms/hashtagcms-java).

By submitting a pull request, you agree that your contribution is licensed
under the same terms as this project (see [LICENSE](LICENSE)).

## Pull Requests

- **Add tests.** A patch without tests covering the change won't be accepted.
- **Document any change in behaviour.** Keep `README.md`, `RUNNING.md`, and the
  relevant file(s) under `docs/` up to date.
- **Add a line to `CHANGELOG.md`** under **Unreleased** for any change users
  will notice, with upgrade steps if they need to do anything.
- **New schema changes are a new Flyway migration.** Never edit
  `V1__baseline.sql`; add a new `V2__`, `V3__`, ... file under
  `hashtagcms-core/src/main/resources/db/hashtagcms/mysql`, `postgresql` and `sqlite` (see
  [docs/02-console-commands.md](docs/02-console-commands.md)).
- **One pull request per feature.** If you want to do more than one thing,
  send multiple pull requests.
- **Send coherent history.** Squash intermediate/fixup commits before
  submitting.
- **Build and test before submitting:**
  ```bash
  mvn clean install
  ```

## Reporting a security issue

See [SECURITY.md](SECURITY.md) — please don't open a public issue for a
vulnerability.

**Happy coding!**
