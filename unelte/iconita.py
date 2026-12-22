# Iconita aplicatiei (adaptiva) si butonul mare de pe ecranul principal.
import os, math
os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
R='app/src/main/res/'
def w(f,s): os.makedirs(os.path.dirname(R+f),exist_ok=True); open(R+f,'w',encoding='utf-8',newline='\n').write(s)
NS='xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"'
def P(a,r,cx=54,cy=53): a=math.radians(a); return '%.2f,%.2f'%(cx+r*math.cos(a),cy+r*math.sin(a))
def arc(a,b,r): return f'M{P(a,r)}A{r},{r} 0,{1 if b-a>180 else 0} 1,{P(b,r)}'
def linie(d,cul,g,cap='round'): return f'<path android:pathData="{d}" android:strokeColor="{cul}" android:strokeWidth="{g}" android:strokeLineCap="{cap}"/>'
def grad(d,g,a,b,x1,y1,x2,y2,ce='strokeColor'):
    return f'<path android:pathData="{d}" android:strokeWidth="{g}" android:strokeLineCap="round"><aapt:attr name="android:{ce}"><gradient android:type="linear" android:startX="{x1}" android:startY="{y1}" android:endX="{x2}" android:endY="{y2}" android:startColor="{a}" android:endColor="{b}"/></aapt:attr></path>'
s=linie(arc(150,390,27),'#26344A',5)+linie(arc(352,390,27),'#F05252',5)+grad(arc(150,318,27),5,'#2563EB','#5EEAD4',27,60,72,34)
for i in range(9):
    a=150+30*i; s+=linie(f'M{P(a,21.5)}L{P(a,19 if i%2 else 17.5)}','#8EA3BF',1.3)
# ac
a=318; s+=f'<path android:fillColor="#F8FAFC" android:pathData="M{P(a-90,1.9)}L{P(a,22)}L{P(a+90,1.9)}Z"/>'
s+='<path android:fillColor="#F8FAFC" android:pathData="M49.8,53a4.2,4.2 0,1 0,8.4 0a4.2,4.2 0,1 0,-8.4 0z"/><path android:fillColor="#0B1220" android:pathData="M52.3,53a1.7,1.7 0,1 0,3.4 0a1.7,1.7 0,1 0,-3.4 0z"/>'
# egalizator
for x,h in ((44,4),(48,8),(52,12),(56,7),(60,10),(64,5)): s+=linie(f'M{x},{78}L{x},{78-h}','#38BDF8',2.4)
w('drawable/ic_semn.xml',f'<vector {NS} android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">{s}</vector>\n')
w('drawable/ic_fond.xml','<shape xmlns:android="http://schemas.android.com/apk/res/android"><gradient android:angle="270" android:startColor="#1B2A41" android:endColor="#090D15"/></shape>\n')
w('drawable/ic_app.xml','<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android"><background android:drawable="@drawable/ic_fond"/><foreground android:drawable="@drawable/ic_semn"/></adaptive-icon>\n')
w('drawable/fond_buton.xml','<shape xmlns:android="http://schemas.android.com/apk/res/android"><gradient android:angle="315" android:startColor="#1B2C45" android:endColor="#0A0F18"/><corners android:radius="22dp"/><stroke android:width="2dp" android:color="#2F8FBF"/></shape>\n')
w('layout/buton.xml','''<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android" android:id="@+id/buton" android:layout_width="match_parent" android:layout_height="match_parent" android:orientation="horizontal" android:gravity="center" android:padding="10dp" android:background="@drawable/fond_buton">
  <ImageView android:layout_width="0dp" android:layout_height="match_parent" android:layout_weight="2" android:scaleType="fitCenter" android:src="@drawable/ic_semn" android:contentDescription="@string/app"/>
  <LinearLayout android:layout_width="0dp" android:layout_height="wrap_content" android:layout_weight="3" android:orientation="vertical">
    <TextView android:layout_width="match_parent" android:layout_height="wrap_content" android:text="AYGO" android:textSize="38sp" android:textStyle="bold" android:letterSpacing="0.06" android:textColor="#F8FAFC" android:maxLines="1"/>
    <TextView android:layout_width="match_parent" android:layout_height="wrap_content" android:text="DASHBOARD" android:textSize="20sp" android:letterSpacing="0.14" android:textColor="#38BDF8" android:maxLines="1"/>
    <TextView android:layout_width="match_parent" android:layout_height="wrap_content" android:text="OBD  ·  RADIO" android:textSize="14sp" android:textColor="#8EA3BF" android:maxLines="1"/>
  </LinearLayout>
</LinearLayout>
''')
w('xml/buton.xml','<appwidget-provider xmlns:android="http://schemas.android.com/apk/res/android" android:minWidth="250dp" android:minHeight="110dp" android:updatePeriodMillis="0" android:initialLayout="@layout/buton" android:previewImage="@drawable/ic_app" android:resizeMode="horizontal|vertical" android:widgetCategory="home_screen"/>\n')
