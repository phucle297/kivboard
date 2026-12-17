"""Stage an isolated lab APK. Run only against git archives, never a working checkout."""
import shutil
import sys
from pathlib import Path

root = Path(sys.argv[1]).resolve()
project = root / 'new'
app = project / 'android/app'
src = app / 'src/main'
pkg = src / 'java/com/kivboard/android'
if not (root / 'old/core').is_dir() or (project / '.git').exists() or (pkg / 'Lab.kt').exists():
    raise SystemExit('Use fresh old and new git archives')

def change(path, original, replacement):
    data = path.read_text()
    assert original in data, original
    path.write_text(data.replace(original, replacement, 1))

for abi in ('arm64-v8a', 'x86_64'):
    target = src / 'jniLibs' / abi
    target.mkdir(exist_ok=True, parents=True)
    shutil.copyfile(root / 'old/android/app/build/generated/kivboard/jniLibs' / abi / 'libkivboard_android.so', target / 'libkb_base.so')
for name in ('vi.txt', 'vi.counts', 'vi.kvt'):
    shutil.copyfile(project / 'core/data' / name, src / 'assets' / name)
change(app / 'build.gradle.kts', 'applicationId = "com.kivboard.android"', 'applicationId = "com.kivboard.android.lab"')
change(app / 'build.gradle.kts', 'dynamicFeatures += ":android:vietnamese"', '')
settings = project / 'settings.gradle.kts'
settings.write_text(''.join(line for line in settings.read_text().splitlines(True)
                            if 'include(":android:vietnamese")' not in line))
manifest = src / 'AndroidManifest.xml'
change(manifest, 'android:label="KivBoard"', 'android:label="KivLab"')
change(manifest, '<activity android:name=".TypingSettings" android:exported="true"', '''<activity android:name=".TypingSettings" android:exported="false"
            android:theme="@android:style/Theme.Material.Light.NoActionBar" />
        <activity android:name=".OldRun" android:process=":old" android:exported="false"
            android:theme="@android:style/Theme.Material.Light.NoActionBar"/>
        <activity android:name=".NewRun" android:process=":new" android:exported="false"
            android:theme="@android:style/Theme.Material.Light.NoActionBar"/>
        <activity android:name=".Lab" android:exported="true"''')
change(manifest, '<queries>', '<queries>\n        <package android:name="com.shopee.vn" />')
# The client can only install one APK. Keep all VI assets in the lab package.
change(pkg / 'KivBoardIme.kt', 'private external fun complete(', 'external fun complete(')
change(pkg / 'KivBoardIme.kt', 'private external fun expandDictionary(', 'external fun expandDictionary(')
change(pkg / 'KivBoardIme.kt', 'private external fun loadVietnamese(', 'external fun loadVietnamese(')

# Only display non-content editor metadata for the Shopee test.
change(pkg / 'KivBoardIme.kt', '        keyboard?.resetTouch(canLearn, canCompose)', '''        if (attribute?.packageName == "com.shopee.vn") {
            notifyUser("Shopee type=" + type.toString(16) + " action=" +
                (attribute.imeOptions and EditorInfo.IME_MASK_ACTION) + " direct=" + directTelex)
        }
        keyboard?.resetTouch(canLearn, canCompose)''')
change(pkg / 'KeyboardView.kt', '        if (event.pointerCount != 1 || resizing)', '''        if (event.actionMasked == MotionEvent.ACTION_UP) DrawTiming.release = event.eventTime
        if (event.pointerCount != 1 || resizing)''')
shutil.copyfile(Path(__file__).with_name('Lab.kt'), pkg / 'Lab.kt')
