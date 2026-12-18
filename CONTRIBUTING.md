# Contributing to Wuxin 五芯

Keep each commit focused on one change. Open one pull request (PR) per task against `main`. We squash each PR into a single commit, so give the PR a title that will make sense in the project history.

## Write a commit message

Use [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/) for commits and PR titles.

```text
type(scope): short description
```

- Write in English. Start the description with an imperative verb such as `add`, `prevent` or `remove`. Skip the final period.
- Use lowercase for the type and scope. Aim for 72 characters or fewer in the title.
- Name the affected area in the scope. Use `agent` for `agent-service`, `mcp` for `mcp-server` or `db` for database changes. Omit the scope for project-wide work.
- Keep a fix and its regression test together. Put unrelated cleanup in a separate commit.
- If the reason is easy to miss, add a blank line and explain it in the commit body.

| Type | When to use it | Example |
| --- | --- | --- |
| `feat` | New behavior | `feat(agent): add a hint endpoint` |
| `fix` | Correct a bug | `fix(mcp): hide feedback from earlier attempts` |
| `refactor` | Restructure code without changing behavior | `refactor(mcp): extract the course access policy` |
| `test` | Add or adjust tests only | `test(mcp): cover revoked course access` |
| `docs` | Change documentation | `docs: add contribution guidelines and MIT license` |
| `build` | Change dependencies or the build | `build: update the Maven wrapper` |
| `ci` | Change automated checks | `ci: run Maven verification on pull requests` |
| `chore` | Other repository maintenance | `chore: ignore local IDE files` |

For a breaking change, add `!` before the colon and explain how callers should migrate. Include the same information in the final squash commit.

```text
feat(mcp)!: rename the feedback tool

BREAKING CHANGE: Replace get_feedback with get_visible_feedback in clients.
```

## From branch to pull request

### 1. Start from the latest main

Use a short branch name such as `fix/mcp-attempt-feedback` or `docs/local-setup`. If a change affects another module's API, agree on the contract with its maintainer first.

```sh
git switch main
git pull --ff-only origin main
git switch -c fix/mcp-attempt-feedback
```

### 2. Check what will go into the commit

Use synthetic examples. Keep credentials, private course material, real student submissions and identifiable logs out of commits, PR descriptions and screenshots.

```sh
git status --short
git add -p
git diff --cached --check
git diff --cached
```

Stage new files by name with `git add <path>`. Review the staged diff again before committing.

### 3. Verify and push

For Java changes, run `./mvnw clean verify` from the repository root with JDK 21. On Windows, use `.\mvnw.cmd`.

PostgreSQL tests are opt-in. For database changes, start Docker, leave `WUXIN_TEST_DB_URL` unset and run `./mvnw clean verify -Dwuxin.testcontainers=true`. See [database testing](mcp-server/README.md#testing) for other options.

For documentation-only changes, preview the rendered Markdown and check the links.

```sh
git commit -m "fix(mcp): hide feedback from earlier attempts"
git push -u origin fix/mcp-attempt-feedback
```

### 4. Review and merge

- Open a PR into `main`. Use the title to describe the combined result of all commits.
- Explain the problem, what changed and how you tested it. Mention any checks you skipped. Link the relevant issue if one exists.
- Request a review from a teammate. Push follow-up commits to the same branch and resolve each discussion once addressed.
- Wait for at least one approval. New reviewable commits dismiss earlier approvals, so ask for another review after pushing changes.
- Choose **Squash and merge**. Check the final commit title and body before confirming the merge.
