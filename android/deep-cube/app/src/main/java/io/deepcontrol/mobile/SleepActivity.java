package io.deepcontrol.mobile;

import android.Manifest;
import android.app.*;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.*;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.content.res.ColorStateList;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.time.ZonedDateTime;
import java.util.*;

public final class SleepActivity extends Activity {
    private static final int PAPER=0xfff7f7f0, WHITE=0xfffffff9, INK=0xff172c24, MUTED=0xff53665c,
            GREEN=0xff194737, LIME=0xffd9e9a1, EDGE=0xffdce2d5;
    private static final String[] LEVELS={"Минимальная","Средняя","Максимальная"};
    private final Locale ru=new Locale("ru");
    private CubeLink cube;
    private SharedPreferences prefs;
    private SharedPreferences devices;
    private String address, model;
    private BluetoothLeScanner scanner;
    private ScanCallback scanCallback;
    private final Handler scanHandler = new Handler(Looper.getMainLooper());
    private final TreeSet<Integer> programs=new TreeSet<>();
    private int selected, hours, minute, power;
    private boolean wake, foreground, attempted, manualOff;
    private TextView chip, heroTag, heroTitle, heroDetail, profileValue, note, action;
    private Row programRow, timeRow, levelRow;
    private Art plot;
    private Dialog sheet;
    private LinearLayout sheetBody;
    private TextView deviceInfo;

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        devices=getSharedPreferences("devices",MODE_PRIVATE);
        loadDevice(devices.getString("last",""));
        build(); render();
    }

    private void loadDevice(String target){
        if(cube!=null)cube.close();
        address=target;
        prefs=getSharedPreferences("cube-"+address,MODE_PRIVATE);
        model=prefs.getString("model","");
        programs.clear();
        addBasePrograms();
        for(String v:prefs.getStringSet("seen",Collections.emptySet())){
            try { int id=Integer.parseInt(v); if(id>=0 && id<=255)programs.add(id); }catch(NumberFormatException ignored){}
        }
        selected=prefs.getInt("program",1);if(!programs.contains(selected))selected=programs.isEmpty()?-1:programs.first();
        hours=prefs.getInt("hours",9);minute=prefs.getInt("wakeMinute",450);
        power=prefs.getInt("power",1);wake=prefs.getBoolean("wake",false);
        cube=new CubeLink(this,address,this::render);
    }

    private void addBasePrograms(){
        if("deep.n".equals(model)) programs.add(1);
        if("deep.r".equals(model)) Collections.addAll(programs,1,3,10,11);
    }

    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private GradientDrawable bg(int col,int radius,int border){
        GradientDrawable g=new GradientDrawable();g.setColor(col);g.setCornerRadius(dp(radius));
        if(border!=0)g.setStroke(dp(1),border);return g;
    }
    private void pad(View v,int l,int t,int r,int b){v.setPadding(dp(l),dp(t),dp(r),dp(b));}
    private void tap(View v,int color,int radius,int border,Runnable callback){
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x224d7455),bg(color,radius,border),null));
        v.setFocusable(true);v.setOnClickListener(view->callback.run());
    }
    private TextView label(String text,int sp,int col,boolean bold){
        TextView t=new TextView(this);t.setText(text);t.setTextSize(sp);t.setTextColor(col);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        t.setIncludeFontPadding(false);return t;
    }
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private void add(LinearLayout l,View v,int gap){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(gap);l.addView(v,p);
    }
    private void fill(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    private void build(){
        LinearLayout root=column();root.setBackgroundColor(PAPER);setContentView(root);
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout page=column();pad(page,20,16,20,10);scroll.addView(page);
        LinearLayout header=row();add(page,header,0);
        ImageView mark=new ImageView(this);mark.setImageResource(getApplicationInfo().icon);
        header.addView(mark,dp(32),dp(32));
        TextView brand=label("Deep Control",18,INK,true);pad(brand,9,0,2,0);fill(header,brand);
        chip=label("",13,GREEN,true);chip.setGravity(Gravity.CENTER);tap(chip,0xffe6edda,22,0,this::showDevice);
        pad(chip,12,0,12,0);chip.setMinHeight(dp(44));header.addView(chip);
        TextView title=label("Сеанс сна",36,INK,true);title.setLetterSpacing(-.04f);add(page,title,19);
        FrameLayout hero=new FrameLayout(this);hero.setBackground(bg(GREEN,24,0));hero.setClipToOutline(true);
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);hp.topMargin=dp(12);page.addView(hero,hp);
        hero.addView(new Art(this,true),new FrameLayout.LayoutParams(-1,-1));
        LinearLayout copy=column();pad(copy,18,18,10,19);
        FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-1,-2);hero.addView(copy,cp);
        heroTag=label("КУБИК   /   DEEP.N",10,LIME,true);heroTag.setLetterSpacing(.15f);add(copy,heroTag,0);
        heroTitle=label("",27,WHITE,true);heroTitle.setLetterSpacing(-.03f);add(copy,heroTitle,24);
        heroDetail=label("",13,0xffd5e0d5,false);add(copy,heroDetail,5);

        TextView options=label("Настройки сеанса",19,INK,true);add(page,options,21);
        LinearLayout card=column();card.setBackground(bg(WHITE,19,EDGE));pad(card,13,2,13,2);add(page,card,9);
        programRow=new Row(card,"Программа",this::showPrograms);divider(card);
        timeRow=new Row(card,"Таймер",this::showTiming);divider(card);
        levelRow=new Row(card,"Интенсивность",this::showLevels);

        LinearLayout graph=column();graph.setBackground(bg(0xffedf1e6,19,0));pad(graph,14,12,14,9);add(page,graph,13);
        LinearLayout gt=row();graph.addView(gt);fill(gt,label("Профиль частоты",16,INK,true));
        profileValue=label("",12,MUTED,false);gt.addView(profileValue);
        plot=new Art(this,false);LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,dp(80));pp.topMargin=dp(5);graph.addView(plot,pp);
        note=label("",13,GREEN,false);note.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(page,note,9);
        LinearLayout dock=column();pad(dock,20,6,20,10);root.addView(dock);
        action=label("",17,WHITE,true);action.setGravity(Gravity.CENTER);action.setMinHeight(dp(52));add(dock,action,0);
        tap(action,GREEN,17,0,this::primary);
    }
    private void divider(LinearLayout l){
        View v=new View(this);v.setBackgroundColor(EDGE);l.addView(v,-1,dp(1));
    }
    private final class Row {
        final LinearLayout line; final TextView value; final String name;
        Row(LinearLayout parent,String name,Runnable click){
            this.name=name;line=row();line.setMinimumHeight(dp(49));parent.addView(line);
            tap(line,Color.TRANSPARENT,8,0,click);pad(line,2,5,2,5);
            fill(line,label(name,14,MUTED,false));value=label("",15,INK,true);value.setGravity(Gravity.END);
            line.addView(value,new LinearLayout.LayoutParams(-2,-2));
            TextView arrow=label("›",24,MUTED,false);pad(arrow,7,0,0,0);line.addView(arrow);
        }
        void set(String s,boolean enabled){value.setText(s);line.setEnabled(enabled);line.setAlpha(enabled?1f:.72f);line.setContentDescription(name+", "+s);}
    }

    private void render(){
        if(cube==null || chip==null)return;
        Protocol.State s=cube.state;
        if(s!=null){
            if(!cube.model.equals(model)){
                model=cube.model;addBasePrograms();
                if(selected<0)selected=1;
            }
            if(!model.equals(prefs.getString("model","")))prefs.edit().putString("model",model).apply();
            if(!model.equals(devices.getString(address,"")) || !address.equals(devices.getString("last","")))
                devices.edit().putString(address,model).putString("last",address).apply();
        }
        boolean active=s!=null && s.active(),editable=!active && !cube.busy();
        if(active && programs.add(s.id)){
            Set<String> seen=new HashSet<>();for(int id:programs)seen.add(""+id);
            prefs.edit().putStringSet("seen",seen).apply();
        }
        if(active && selected!=s.id){selected=s.id;prefs.edit().putInt("program",selected).apply();}
        chip.setText((s!=null?"●  ":"")+cube.status);chip.setContentDescription(cube.status+". О кубике");
        heroTag.setText(model.isEmpty()?"КУБИК DEEP":"КУБИК   /   "+model.toUpperCase(Locale.ROOT));
        heroTitle.setText(active?(s.mode==0xbb?"На паузе":"Сеанс идёт"):s!=null?"В ожидании":cube.open()?"Подключение":"Нет связи");
        String detail=active?Catalog.title(s.id):s!=null?"Кубик готов к запуску":cube.open()?"Устанавливаем связь с кубиком":"Подключите кубик по Bluetooth";
        double fraction=-1;String timerSource="";
        if(active){
            int remaining=-1;
            if(s.hasTimer()){fraction=(double)s.elapsed/s.total;remaining=s.total-s.elapsed;timerSource="кубик";}
            else if(cube.localId==s.id){
                int elapsed=(int)((SystemClock.elapsedRealtime()-cube.localStart)/1000);
                if(elapsed>=0 && elapsed<cube.localSeconds){
                    fraction=(double)elapsed/cube.localSeconds;remaining=cube.localSeconds-elapsed;timerSource="телефон";
                }
            }
            if(remaining>=0) detail+="  ·  "+String.format(ru,"%d:%02d:%02d",remaining/3600,remaining/60%60,remaining%60)+" до конца";
            else detail+="  ·  время неизвестно";
            if(s.percent<=100)detail+="  ·  "+s.percent+" %";
        }
        heroDetail.setText(detail);
        programRow.set(selected<0?"—":Catalog.title(selected),editable && !programs.isEmpty());
        timeRow.set(wake?"К "+clockText():hours+" ч",editable);
        String level=LEVELS[power];
        if(active){level=s.power==0?LEVELS[0]:s.power==127?LEVELS[1]:s.power==255?LEVELS[2]:"—";}
        levelRow.set(level,editable);
        plot.program=selected;plot.progress=fraction;plot.invalidate();
        int[][] points=Protocol.profile(selected);
        profileValue.setText(points==null?"Нет профиля":fraction<0?"Гц":String.format(ru,"≈ %.1f Гц · %s",Protocol.frequency(points,fraction),timerSource));
        plot.setVisibility(points==null?View.GONE:View.VISIBLE);
        action.setText(cube.busy()?"Ждём подтверждения…":active?"Остановить сеанс":s!=null?"Начать сеанс":cube.open()?"Подключение…":"Подключить кубик");
        boolean enable=!cube.busy() && (s!=null?(active || Protocol.supportsStart(cube.model,selected)):!cube.open());
        action.setEnabled(enable);action.setAlpha(enable?1f:.55f);
        note.setText(cube.message);note.setVisibility(cube.message.isEmpty()?View.GONE:View.VISIBLE);
        if(deviceInfo!=null)deviceInfo.setText(info());
    }
    private String clockText(){return String.format(ru,"%02d:%02d",minute/60,minute%60);}
    private String info(){
        return (model.isEmpty()?"Кубик Deep":model)+"\n"+address+"\n\n"+cube.status+
                (cube.firmware.isEmpty()?"":"\nПрошивка  "+cube.firmware)+(cube.hardware.isEmpty()?"":"\nАппаратная версия  "+cube.hardware)+
                (cube.state==null?"":cube.hasSettings?"\nСервис настроек обнаружен.":"\nКубик не предоставляет настройки света и вибрации.");
    }

    private void primary(){
        if(cube.state==null){manualOff=false;connect();return;}
        if(cube.state.active()){cube.request(-1,0,0);return;}
        try{
            int seconds=wake?Protocol.untilWake(minute,ZonedDateTime.now()):hours*3600;
            cube.request(selected,Protocol.POWERS[power],seconds);
        }catch(IllegalArgumentException ex){cube.message=ex.getMessage();render();}
    }
    private void connect(){
        if(Build.VERSION.SDK_INT>=31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},12);return;
        }
        if(address.isEmpty()){showDevices();return;}
        cube.connect();
    }
    @Override protected void onStart(){super.onStart();foreground=true;if(!manualOff && !attempted){attempted=true;connect();}}
    @Override protected void onStop(){
        super.onStop();foreground=false;
        if(scanCallback!=null && sheet!=null)sheet.dismiss();
        stopScan();cube.close();attempted=false;render();
    }
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] grants){
        super.onRequestPermissionsResult(code,p,grants);
        if(code==13){
            if(foreground && hasScanPermission())searchNearby();
            else if(foreground){cube.message="Для поиска поблизости разрешите Bluetooth или введите адрес кубика.";render();showAddress();}
            return;
        }
        if(code!=12)return;
        if(grants.length>0 && grants[0]==PackageManager.PERMISSION_GRANTED){if(foreground && !cube.open())connect();}
        else{cube.message="Для связи с кубиком разрешите доступ к устройствам поблизости в настройках Android.";render();}
    }

    private void openSheet(String title){
        stopScan();deviceInfo=null;
        if(sheet!=null)sheet.dismiss();
        sheet=new Dialog(this);sheet.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setBackground(bg(PAPER,24,0));
        sheetBody=column();pad(sheetBody,22,12,22,16);scroll.addView(sheetBody);
        View handle=new View(this);handle.setBackground(bg(0xffb7c3b4,4,0));
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(dp(35),dp(4));hp.gravity=Gravity.CENTER_HORIZONTAL;sheetBody.addView(handle,hp);
        add(sheetBody,label(title,23,INK,true),17);
        sheet.setContentView(scroll);Window window=sheet.getWindow();
        window.setBackgroundDrawableResource(android.R.color.transparent);window.setGravity(Gravity.BOTTOM);
        window.setLayout(-1,-2);window.setNavigationBarColor(PAPER);
        sheet.setOnDismissListener(d->{if(d==sheet){deviceInfo=null;stopScan();}});sheet.show();
    }
    private void choice(String text,boolean chosen,Runnable callback){
        TextView t=label((chosen?"✓    ":"")+text,16,chosen?GREEN:INK,chosen);
        t.setGravity(Gravity.CENTER_VERTICAL);t.setMinHeight(dp(47));pad(t,12,4,12,4);
        tap(t,chosen?0xffe3eedb:Color.TRANSPARENT,12,0,()->{sheet.dismiss();callback.run();render();});add(sheetBody,t,4);
    }
    private void showDevice(){
        openSheet("Мой кубик");deviceInfo=label(info(),15,MUTED,false);add(sheetBody,deviceInfo,15);
        boolean connected=cube.open();choice(connected?"Отключить":"Подключить",false,()->{
            manualOff=connected;if(connected){cube.close();cube.message="";}else connect();
        });
        if(!cube.busy())choice("Выбрать другой кубик",false,this::showDevices);
    }

    private void selectDevice(String target){
        stopScan();
        loadDevice(target);
        manualOff=false;connect();render();
    }
    private void showDevices(){
        openSheet("Мои кубики");
        TreeSet<String> known=new TreeSet<>();
        for(String key:devices.getAll().keySet()) if(BluetoothAdapter.checkBluetoothAddress(key))known.add(key);
        for(String id:known){
            String name=devices.getString(id,"deep.n");
            choice(name+"  ·  "+id,address.equals(id),()->selectDevice(id));
        }
        choice("Найти поблизости",false,this::requestScan);
        choice("Ввести Bluetooth-адрес",false,this::showAddress);
    }
    private void showAddress(){
        openSheet("Bluetooth-адрес кубика");
        EditText field=new EditText(this);
        field.setSingleLine(true);field.setHint("AA:BB:CC:DD:EE:FF");add(sheetBody,field,14);
        TextView submit=label("Подключить",16,GREEN,true);submit.setMinHeight(dp(48));submit.setGravity(Gravity.CENTER);
        tap(submit,0xffe3eedb,12,0,()->{
            String target=field.getText().toString().trim().replace('-',':').toUpperCase(Locale.ROOT);
            if(!BluetoothAdapter.checkBluetoothAddress(target)){field.setError("Нужны шесть пар символов от 00 до FF.");return;}
            sheet.dismiss();selectDevice(target);
        });
        add(sheetBody,submit,10);
    }
    private String scanPermission(){
        return Build.VERSION.SDK_INT>=31 ? Manifest.permission.BLUETOOTH_SCAN : Manifest.permission.ACCESS_FINE_LOCATION;
    }
    private boolean hasScanPermission(){
        return checkSelfPermission(scanPermission())==PackageManager.PERMISSION_GRANTED;
    }
    private void requestScan(){
        if(hasScanPermission())searchNearby();
        else requestPermissions(new String[]{scanPermission()},13);
    }
    private void searchNearby(){
        openSheet("Кубики поблизости");
        Dialog owner=sheet;
        TextView hint=label("Идёт поиск…",14,MUTED,false);add(sheetBody,hint,12);
        choice("Ввести Bluetooth-адрес",false,this::showAddress);
        Set<String> found=new HashSet<>();
        BluetoothManager manager=getSystemService(BluetoothManager.class);
        BluetoothAdapter adapter=manager==null?null:manager.getAdapter();
        try {
            scanner=adapter==null?null:adapter.getBluetoothLeScanner();
            if(scanner==null){hint.setText("Включите Bluetooth для поиска.");return;}
            scanCallback=new ScanCallback(){
                @Override public void onScanResult(int type,ScanResult result){
                    if(owner!=sheet || !owner.isShowing() || scanCallback!=this)return;
                    ScanRecord record=result.getScanRecord();
                    if(record==null)return;
                    String name=record.getDeviceName();
                    boolean service=record.getServiceUuids()!=null && record.getServiceUuids().contains(new ParcelUuid(CubeLink.SERVICE));
                    if(!service && (name==null || !name.toLowerCase(Locale.ROOT).startsWith("deep")))return;
                    String id=result.getDevice().getAddress();
                    if(found.add(id))choice((name==null?"Deep":name)+"  ·  "+id,false,()->selectDevice(id));
                }
                @Override public void onScanFailed(int code){
                    if(scanCallback==this){stopScan();hint.setText("Поиск недоступен. Можно подключиться по адресу.");}
                }
            };
            scanner.startScan(Collections.emptyList(),new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),scanCallback);
            scanHandler.postDelayed(()->{
                stopScan();hint.setText(found.isEmpty()?"Кубики не найдены. Проверьте питание или введите адрес.":"Выберите свой кубик.");
            },10000);
        }catch(SecurityException | IllegalStateException e){stopScan();hint.setText("Поиск недоступен. Проверьте разрешения Bluetooth.");}
    }
    private void stopScan(){
        scanHandler.removeCallbacksAndMessages(null);
        if(scanner!=null && scanCallback!=null){
            try{scanner.stopScan(scanCallback);}catch(SecurityException | IllegalStateException ignored){}
        }
        scanner=null;scanCallback=null;
    }
    private void showPrograms(){
        openSheet("Программа");
        for(int id:programs)choice(Catalog.title(id),id==selected,()->{selected=id;prefs.edit().putInt("program",id).apply();});
        if("deep.n".equals(model) && !programs.contains(10)){
            add(sheetBody,label("«Сон медведя» появится здесь, когда кубик сообщит о её запуске. Для deep.n она входит в расширенную подписку Deep.",13,MUTED,false),13);
        }
    }
    private void showLevels(){
        openSheet("Интенсивность");
        for(int i=0;i<LEVELS.length;i++){final int index=i;
            choice(LEVELS[i],i==power,()->{power=index;prefs.edit().putInt("power",index).apply();});}
    }
    private void showTiming(){
        openSheet("Таймер сеанса");
        choice("Ко времени подъёма  ·  "+clockText(),wake,()->new TimePickerDialog(this,(v,h,m)->{
            minute=h*60+m;wake=true;prefs.edit().putInt("wakeMinute",minute).putBoolean("wake",true).apply();render();
        },minute/60,minute%60,true).show());
        TextView duration=label("Длительность",14,MUTED,true);add(sheetBody,duration,14);
        LinearLayout group=null;
        for(int i=0;i<Protocol.HOURS.length;i++){
            int h=Protocol.HOURS[i];if(i%4==0){group=row();add(sheetBody,group,6);}
            TextView cell=label(h+" ч",16,INK,true);cell.setGravity(Gravity.CENTER);cell.setMinHeight(dp(48));
            tap(cell,!wake&&hours==h?0xffdceacb:WHITE,12,EDGE,()->{
                sheet.dismiss();hours=h;wake=false;prefs.edit().putInt("hours",h).putBoolean("wake",false).apply();render();
            });
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);if(i%4!=0)lp.leftMargin=dp(6);group.addView(cell,lp);
        }
    }
}
