# Security

## Reporting a security problem

Please don't open a public issue for a security problem, so it can be fixed before others learn about it. Report it privately instead:

- **GitHub:** the [Security tab](https://github.com/snooptiger9/bkey-keyboard/security) → **Report a vulnerability**
- **Email:** **lvl60me@gmail.com**

Please include the build (bkey, bkey for Google Play or bkey Plus), its version, your Android version and the steps to reproduce it. Don't send real passwords or messages.

## Supported versions

Fixes go into the latest release. Please update before reporting, in case it is already fixed.

## Checking that an APK is official

Every official build is signed with the same certificate. Run `apksigner verify --print-certs bkey.apk` and compare the SHA-256:

```
4b805884f23886f28b0ce4c53fd4b0a147c77f79d0840e964279cca75fc445d4
```

If it doesn't match, the APK didn't come from this project.
