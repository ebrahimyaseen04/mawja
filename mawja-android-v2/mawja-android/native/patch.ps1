# Installs the native ExoPlayer screens into the generated Android project (safe to run again).
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$java = Join-Path $root 'android\app\src\main\java\com\mawja\player'
New-Item -ItemType Directory -Force -Path $java | Out-Null
Copy-Item (Join-Path $PSScriptRoot '*.java') $java -Force

$m = Join-Path $root 'android\app\src\main\AndroidManifest.xml'
$x = [IO.File]::ReadAllText($m)
# player activity (replace any older entry)
$x = [regex]::Replace($x, '\s*<activity\s[^>]*android:name="\.PlayerActivity"[^>]*/>', '')
$act = '<activity android:name=".PlayerActivity" android:exported="false" android:supportsPictureInPicture="true" android:resizeableActivity="true" android:configChanges="orientation|screenSize|screenLayout|keyboard|keyboardHidden|smallestScreenSize|uiMode|navigation" android:screenOrientation="sensorLandscape" android:theme="@android:style/Theme.Black.NoTitleBar.Fullscreen" />'
$x = $x.Replace('</application>', "    $act`r`n    </application>")
# picture-in-picture for live TV in the main screen
if ($x -notmatch 'MainActivity"\s+android:supportsPictureInPicture') {
  $x = $x.Replace('android:name=".MainActivity"', 'android:name=".MainActivity" android:supportsPictureInPicture="true" android:resizeableActivity="true"')
}
[IO.File]::WriteAllText($m, $x)

$g = Join-Path $root 'android\app\build.gradle'
$y = [IO.File]::ReadAllText($g)
if ($y -notmatch 'media3') {
  $y += "`r`n`r`ndependencies {`r`n    implementation 'androidx.media3:media3-exoplayer:1.10.1'`r`n    implementation 'androidx.media3:media3-exoplayer-hls:1.10.1'`r`n    implementation 'androidx.media3:media3-ui:1.10.1'`r`n}`r`n"
  [IO.File]::WriteAllText($g, $y)
}
# Android TV / Fire TV: launcher entry and banner
$m = Join-Path $root 'android\app\src\main\AndroidManifest.xml'
$x = [IO.File]::ReadAllText($m)
if ($x -notmatch 'android.software.leanback') {
  $x = ([regex]'(\s*)<application').Replace($x, '$1<uses-feature android:name="android.software.leanback" android:required="false" />$1<uses-feature android:name="android.hardware.touchscreen" android:required="false" />$1<application', 1)
}
if ($x -notmatch 'android:banner=') {
  $x = ([regex]'<application').Replace($x, '<application android:banner="@drawable/tv_banner"', 1)
}
if ($x -notmatch 'LEANBACK_LAUNCHER') {
  $x = ([regex]'(<category android:name="android.intent.category.LAUNCHER"\s*/>)').Replace($x, '$1<category android:name="android.intent.category.LEANBACK_LAUNCHER" />', 1)
}
[IO.File]::WriteAllText($m, $x)
$drw = Join-Path $root 'android\app\src\main\res\drawable'
New-Item -ItemType Directory -Force -Path $drw | Out-Null
Copy-Item (Join-Path $root 'resources\tv-banner.png') (Join-Path $drw 'tv_banner.png') -Force
# app name under the icon
$sx = Join-Path $root 'android\app\src\main\res\values\strings.xml'
if (Test-Path $sx) {
  $z = [IO.File]::ReadAllText($sx)
  $z = [regex]::Replace($z, '<string name="app_name">[^<]*</string>', '<string name="app_name">Mawja</string>')
  $z = [regex]::Replace($z, '<string name="title_activity_main">[^<]*</string>', '<string name="title_activity_main">Mawja</string>')
  [IO.File]::WriteAllText($sx, $z)
}
# --- in-app updates: permission to install the downloaded APK + FileProvider for the cache folder ---
$m = Join-Path $root 'android\app\src\main\AndroidManifest.xml'
$x = [IO.File]::ReadAllText($m)
if ($x -notmatch 'REQUEST_INSTALL_PACKAGES') {
  $x = ([regex]'(\s*)<application').Replace($x, '$1<uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />$1<application', 1)
}
if ($x -notmatch 'androidx.core.content.FileProvider') {
  $prov = '<provider android:name="androidx.core.content.FileProvider" android:authorities="${applicationId}.fileprovider" android:exported="false" android:grantUriPermissions="true"><meta-data android:name="android.support.FILE_PROVIDER_PATHS" android:resource="@xml/file_paths" /></provider>'
  $x = $x.Replace('</application>', "    $prov`r`n    </application>")
}
[IO.File]::WriteAllText($m, $x)
$xmlDir = Join-Path $root 'android\app\src\main\res\xml'
New-Item -ItemType Directory -Force -Path $xmlDir | Out-Null
$fp = Join-Path $xmlDir 'file_paths.xml'
$fpx = if (Test-Path $fp) { [IO.File]::ReadAllText($fp) } else { '' }
if ($fpx -notmatch '<cache-path') {
  [IO.File]::WriteAllText($fp, "<?xml version=`"1.0`" encoding=`"utf-8`"?>`r`n<paths xmlns:android=`"http://schemas.android.com/apk/res/android`">`r`n    <external-path name=`"my_images`" path=`".`" />`r`n    <cache-path name=`"my_cache_images`" path=`".`" />`r`n</paths>`r`n")
}

# --- version number + permanent signing key (same key every build, so updates install over the old app) ---
$v = Get-Content -Raw -Encoding UTF8 (Join-Path $root 'version.json') | ConvertFrom-Json
$g = Join-Path $root 'android\app\build.gradle'
$y = [IO.File]::ReadAllText($g)
$y = [regex]::Replace($y, '(?s)\r?\n// >>> mawja.*?// <<< mawja\r?\n?', '')
$blk = @"

// >>> mawja
android {
    defaultConfig {
        versionCode $($v.code)
        versionName "$($v.name)"
    }
    signingConfigs {
        mawja {
            storeFile rootProject.file('../mawja-key.jks')
            storePassword 'android'
            keyAlias 'androiddebugkey'
            keyPassword 'android'
        }
    }
    buildTypes {
        debug { signingConfig signingConfigs.mawja }
        release {
            signingConfig signingConfigs.mawja
            minifyEnabled false
            shrinkResources false
        }
    }
    lint {
        checkReleaseBuilds false
        abortOnError false
    }
}
// <<< mawja
"@
[IO.File]::WriteAllText($g, $y.TrimEnd() + "`r`n" + $blk)
Write-Host ("    version " + $v.name + " (" + $v.code + "), signed with mawja-key.jks")
Write-Host '    native player ready'
