# Contributing to OffloadX

The Android app lives in `app/` and the Django hub lives in `backend/`. Start with the [quick start](README.md#quick-start) and the [hub setup guide](backend/README_SERVER.md).

## Before opening a pull request

1. Branch from `main` and keep the change focused.
2. Run the checks for the component you changed.
3. Open a pull request targeting `main`. Describe the behavior before and after the change and record the checks you ran. For UI changes, attach a screenshot or a short recording.

Run Android unit tests from the repository root with `./gradlew testDebugUnitTest` or `gradlew.bat testDebugUnitTest` on Windows. Use Android Studio to verify device-specific behavior such as sign-in, file selection and downloads.

Run Django checks from `backend/` after installing its requirements.

```sh
python manage.py check
python manage.py test
```

Keep Firebase service-account keys, local configuration and sample uploads out of commits. Use the [issue templates](https://github.com/Pratik0182/OffloadX/issues/new/choose) for bugs and feature requests.

## Branches and releases

Open focused PRs from short-lived branches. OffloadX uses `main` as its integration branch and `release/rolling-alpha` to publish test downloads. Stable versions are identified by release tags. Delete merged working branches after checking their commits are reachable from `main`. Keep open PR branches and the rolling release branch.
