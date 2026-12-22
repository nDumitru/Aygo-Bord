# Scrie o singura data iconitele, manifestul, tema si fisierele Gradle.
import os
os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
def w(f, s):
    os.makedirs(os.path.dirname(f) or '.', exist_ok=True)
    open(f, 'w', encoding='utf-8', newline='\n').write(s)
R = 'app/src/main/res/'
def icon(n, umplut='', linii=''):
    s = '<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">'
    if umplut: s += f'<path android:fillColor="#FFFFFF" android:pathData="{umplut}"/>'
    if linii: s += f'<path android:strokeColor="#FFFFFF" android:strokeWidth="1.9" android:strokeLineCap="round" android:strokeLineJoin="round" android:pathData="{linii}"/>'
    w(R + f'drawable/{n}.xml', s + '</vector>\n')
icon('ic_canta', 'M7,4v16l13,-8z')
icon('ic_pauza', 'M6,5h4v14h-4zM14,5h4v14h-4z')
icon('ic_inainte', 'M5,5v14l10,-7zM16,5h3v14h-3z')
icon('ic_inapoi', 'M19,5v14l-10,-7zM5,5h3v14h-3z')
icon('ic_bord', '', 'M4.5,18.5a9,9 0,1 1,15 0M12,14l4,-5M12,14.5v0.01')
icon('ic_motor', '', 'M8,8h6l2,2.5h2v-1.5h3v8h-3v-2h-1.5l-2,3h-7l-2,-3h-1v-5h1.5zM8.5,5h5M11,5v3M2,10v5')
icon('ic_puls', '', 'M2,12h4l3,-7 5,14 3,-7h5')
icon('ic_istoric', '', 'M4,12a8,8 0,1 0,2.5 -5.8L4,8.5M4,4v4.5h4.5M12,8v4.5l3,2')
icon('ic_setari', '', 'M4,7h9M17,7h3M4,17h3M11,17h9M15,5v4M9,15v4')
icon('ic_atentie', '', 'M12,4L21,20H3zM12,10v4M12,17v0.01')
stea = 'M12,3l2.8,5.9 6.2,0.9 -4.5,4.5 1.1,6.4L12,17.6l-5.6,3.1 1.1,-6.4L3,9.8l6.2,-0.9z'
icon('ic_stea', stea); icon('ic_stea_gol', '', stea)
# ic_app e facuta de iconita.py
w(R + 'values/styles.xml', '''<?xml version="1.0" encoding="utf-8"?>
<resources>
  <style name="T" parent="@android:style/Theme.Material.NoActionBar"><item name="android:windowBackground">@color/fond</item><item name="android:colorAccent">#38BDF8</item><item name="android:windowFullscreen">true</item><item name="android:windowAnimationStyle">@null</item></style>
  <color name="fond">#0B0E14</color>
</resources>
''')
w(R + 'layout/principal.xml', '''<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android" android:layout_width="match_parent" android:layout_height="match_parent" android:orientation="vertical" android:weightSum="600" android:background="@color/fond">
  <FrameLayout android:id="@+id/bara" android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="48"/>
  <FrameLayout android:id="@+id/cadru" android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="490"/>
  <FrameLayout android:id="@+id/meniu" android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="62"/>
</LinearLayout>
''')
w('unelte/pastreaza.pro', '-keep class ro.aygo.dashboard.* extends android.** { <init>(...); }\n-keep class ro.radiovintage.RadioService { <init>(); }\n-dontobfuscate\n-dontwarn **\n-ignorewarnings\n')
print('scris')
