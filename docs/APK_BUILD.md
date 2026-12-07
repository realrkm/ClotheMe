# Android Production APK Build Instructions

## Prerequisites

- **JDK 17** (`JAVA_HOME` pointing to JDK 17)
- **Android SDK** with Platform API 35 (`android-35`) and Build Tools `35.0.0`
- Gradle Wrapper (`android/gradlew` or `android/gradlew.bat` — Gradle 8.10.2)

## 1. Configure Local SDK Path

Create `android/local.properties` (gitignored):
```properties
sdk.dir=C\:\\Users\\<USER>\\AppData\\Local\\Android\\Sdk
```

## 2. Generate a Production Release Keystore

```powershell
cd android
keytool -genkeypair -v `
  -keystore clotheme-release.jks `
  -alias clotheme `
  -keyalg RSA -keysize 2048 -validity 10000 `
  -storepass <STRONG_PASSWORD> `
  -keypass <STRONG_PASSWORD> `
  -dname "CN=ClotheMe Studio, OU=Mobile, O=ClotheMe, L=London, ST=London, C=GB"
```

Create `android/signing.properties` (strictly gitignored):
```properties
storeFile=clotheme-release.jks
storePassword=<STRONG_PASSWORD>
keyAlias=clotheme
keyPassword=<STRONG_PASSWORD>
```

> **Security**: Never commit `*.jks`, `*.keystore`, or `signing.properties` to source control.

## 3. Build the Signed Production APK

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
cd android
.\gradlew.bat assembleRelease --no-daemon
```

The signed, R8-minified, resource-shrunk production APK is generated at:
```
android/app/build/outputs/apk/release/app-release.apk
```

## 4. Install on a Connected Android Device

```powershell
adb install -r android/app/build/outputs/apk/release/app-release.apk
```
