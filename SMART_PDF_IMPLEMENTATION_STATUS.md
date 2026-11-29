# Smart PDF V1 implementation status

## Applied in this source package
- Rebranded display name, project name and Android application ID.
- Retained the supplied PDF reader/library/annotation implementation.
- Replaced the CI workflow with a full test + lint + APK pipeline.
- Documented fresh-install and signing implications.

## Not yet implemented / must not be represented as complete
- LinguaFloat module source integration (translation, speech, pronunciation, floating assistant).
- Secure first-run owner PIN flow and recovery.
- Full Smart PDF tablet dashboard redesign.
- Smart calendar extraction and event creation.
- Device-level kiosk / managed-device configuration.

## Release gate
Do not call this a finished V1 or distribute as production until all items above are implemented and the workflow passes on the target repository.
