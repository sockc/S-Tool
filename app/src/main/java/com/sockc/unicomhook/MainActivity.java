package com.sockc.unicomhook;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.text.InputType;
import android.widget.EditText;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.CheckBox;
import android.content.pm.ApplicationInfo;
import android.graphics.drawable.Drawable;
import android.text.TextWatcher;
import android.text.Editable;
import android.text.TextUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;

import java.text.DateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class MainActivity extends Activity {

    private static final int COLOR_BG =
            Color.rgb(241, 246, 253);
    private static final int COLOR_CARD =
            Color.WHITE;
    private static final int COLOR_TEXT =
            Color.rgb(20, 35, 57);
    private static final int COLOR_SUBTEXT =
            Color.rgb(103, 109, 120);
    private static final int COLOR_ACCENT =
            Color.rgb(22, 103, 238);
    private static final int COLOR_OK =
            Color.rgb(26, 143, 86);
    private static final int COLOR_WARN =
            Color.rgb(197, 119, 0);
    private static final int COLOR_SUBCARD =
            Color.rgb(248, 249, 251);

    private SharedPreferences preferences;
    private boolean crossProcessAvailable;
    private boolean updatingSwitches;
    private static final int BACKUP_EXPORT=8711,BACKUP_IMPORT=8712;
    private boolean backupBusy;

    private TextView configStatus;
    private TextView enabledSummary;
    private TextView installedSummary;
    private TextView injectionSummary;
    private TextView changedSummary;
    private TextView universalAppSummary;
    private TextView smsNotificationStatus;

    private final Map<String, TextView> universalMenuStatusViews =
            new LinkedHashMap<>();

    private final Map<String, Switch> switches =
            new LinkedHashMap<>();

    private final Map<String, TextView> subSummaryViews =
            new LinkedHashMap<>();

    private final Map<String, TextView> targetStatusViews =
            new LinkedHashMap<>();

    private final Map<String, LinearLayout> subContainers =
            new LinkedHashMap<>();

    private final View[] pages=new View[4];
    private final TextView[] navLabels=new TextView[4];
    private final ImageView[] navIcons=new ImageView[4];
    private final LinearLayout[] navItems=new LinearLayout[4];
    private final String[] navGlyphs={"home","apps","chart","settings"};
    private int currentPage;
    private LinearLayout enabledTiles, appDirectory, statsDirectory, dashboardShortcuts, dedicatedList;
    private TextView homeState, homeScope, homeEnabled, homeBlocked, homeEnabledHeading, appsHeading;
    private EditText appSearch;
    private CheckBox showSystemApps;
    private final List<ApplicationInfo> installedApps=new ArrayList<>();
    private final Map<String,String> appLabels=new HashMap<>();
    private final Map<String,Drawable.ConstantState> appIcons=new LinkedHashMap<String,Drawable.ConstantState>(128,0.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<String,Drawable.ConstantState> eldest){return size()>96;}
    };
    private final android.os.Handler uiHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable searchRefresh=()->{if(this.uiBuilt&&!isFinishing()&&!isDestroyed()&&currentPage==1)renderApps();};
    private final Runnable scopeRefresh=()->{if(this.uiBuilt&&this.scopeListenerAdded&&!isFinishing()&&!isDestroyed())refreshSummary();};
    private final Map<String,View> featureCards=new LinkedHashMap<>();
    private ScrollView appsScroll;
    private boolean uiBuilt, rendering, scopeListenerAdded;
    private final ScopeServiceBridge.ServiceListener homeScopeListener=()->runOnUiThread(()->{
        if(uiBuilt&&scopeListenerAdded&&!isDestroyed()&&!isFinishing()){
            uiHandler.removeCallbacks(scopeRefresh);uiHandler.postDelayed(scopeRefresh,120);
        }
    });

    @Override
    protected void onCreate(
            Bundle savedInstanceState
    ) {
        super.onCreate(savedInstanceState);

        getWindow().setStatusBarColor(
                Color.WHITE
        );
        getWindow().setNavigationBarColor(
                COLOR_BG
        );
        getWindow()
                .getDecorView()
                .setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                );

        ScopeServiceBridge.initialize();

        FeaturePrefs.OpenResult openResult =
                FeaturePrefs.open(this);

        preferences =
                openResult.preferences;
        crossProcessAvailable =
                openResult.crossProcessAvailable;

        reloadInstalledApps();
        setContentView(buildContent());
        uiBuilt=true;
        if(savedInstanceState!=null){
            appFilter=Math.max(0,Math.min(3,savedInstanceState.getInt("app_filter",0)));
            showSystemApps.setChecked(savedInstanceState.getBoolean("app_system",false));
            appSearch.setText(savedInstanceState.getString("app_query",""));updateAppFilters();
            appPageLimit=Math.max(60,savedInstanceState.getInt("app_limit",60));
            pendingAppScroll=savedInstanceState.getInt("app_scroll",0);
            showPage(Math.max(0,Math.min(3,savedInstanceState.getInt("page",0))));
        }else showPage(0);
    }

    @Override
    protected void onResume() {
        super.onResume();

        if(!scopeListenerAdded){ScopeServiceBridge.addListener(homeScopeListener);scopeListenerAdded=true;}
        ScopeServiceBridge.refreshScope();
        reloadInstalledApps();
        if (configStatus != null) {
            refreshSummary();
            refreshUniversalMenuStatuses();
            refreshSmsNotificationStatus();
        }
    }

    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putInt("page",currentPage);out.putInt("app_filter",appFilter);
        out.putInt("app_limit",appPageLimit);out.putBoolean("app_system",showSystemApps.isChecked());
        out.putString("app_query",appSearch.getText().toString());out.putInt("app_scroll",appsScroll.getScrollY());
    }
    @Override protected void onPause(){
        if(scopeListenerAdded){ScopeServiceBridge.removeListener(homeScopeListener);scopeListenerAdded=false;}
        uiHandler.removeCallbacks(scopeRefresh);uiHandler.removeCallbacks(searchRefresh);
        super.onPause();
    }
    @Override public void onBackPressed(){
        if(currentPage!=0){showPage(0);return;}
        super.onBackPressed();
    }
    private View buildContent(){
        LinearLayout root=vertical();root.setBackgroundColor(COLOR_BG);
        FrameLayout host=new FrameLayout(this);root.addView(host,new LinearLayout.LayoutParams(-1,0,1f));
        pages[0]=buildHomePage();pages[1]=buildAppsPage();pages[2]=buildStatsPage();pages[3]=buildSettingsPage();
        for(View page:pages){host.addView(page,new FrameLayout.LayoutParams(-1,-1));page.setVisibility(View.GONE);}
        LinearLayout nav=row();nav.setPadding(dp(8),dp(6),dp(8),dp(6));nav.setBackground(rounded(Color.WHITE,18));nav.setElevation(dp(4));
        String[] labels={"首页","应用","统计","设置"};
        for(int i=0;i<4;i++){
            final int index=i;LinearLayout cell=vertical();cell.setGravity(Gravity.CENTER);cell.setPadding(dp(2),dp(5),dp(2),dp(5));
            ImageView icon=new ImageView(this);icon.setImageDrawable(new HomeGlyph(navGlyphs[i],COLOR_SUBTEXT));cell.addView(icon,new LinearLayout.LayoutParams(dp(23),dp(23)));
            TextView label=text(labels[i],12,COLOR_SUBTEXT,Typeface.BOLD);label.setGravity(Gravity.CENTER);cell.addView(label,topMargin(dp(3)));
            cell.setContentDescription(labels[i]);cell.setFocusable(true);cell.setOnClickListener(v->showPage(index));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(56),1f);lp.setMargins(dp(3),0,dp(3),0);nav.addView(cell,lp);navLabels[i]=label;navIcons[i]=icon;navItems[i]=cell;
        }
        root.addView(nav,new LinearLayout.LayoutParams(-1,-2));return root;
    }
    private void showPage(int index){
        uiHandler.removeCallbacks(searchRefresh);
        if(currentPage==1&&index!=1&&appSearch!=null){
            android.view.inputmethod.InputMethodManager imm=(android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
            if(imm!=null)imm.hideSoftInputFromWindow(appSearch.getWindowToken(),0);appSearch.clearFocus();
        }
        currentPage=index;
        for(int i=0;i<4;i++){boolean on=i==index;pages[i].setVisibility(on?View.VISIBLE:View.GONE);navLabels[i].setTextColor(on?COLOR_ACCENT:COLOR_SUBTEXT);navIcons[i].setImageDrawable(new HomeGlyph(navGlyphs[i],on?COLOR_ACCENT:COLOR_SUBTEXT));navItems[i].setBackground(rounded(on?0xffe5efff:Color.TRANSPARENT,15));navItems[i].setSelected(on);}
        if(uiBuilt)refreshSummary();
    }
    private GradientDrawable rounded(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private GradientDrawable gradient(int start,int end,int radius){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{start,end});d.setCornerRadius(dp(radius));return d;}
    private ScrollView pageScroll(){ScrollView s=new ScrollView(this);s.setFillViewport(true);s.setClipToPadding(false);s.setVerticalScrollBarEnabled(false);return s;}
    private LinearLayout pageBody(ScrollView s){LinearLayout b=vertical();b.setPadding(dp(16),dp(14),dp(16),dp(20));s.addView(b,new ScrollView.LayoutParams(-1,-2));return b;}
    private LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);return r;}
    private void weight(LinearLayout r,View v){r.addView(v,new LinearLayout.LayoutParams(0,-2,1f));}
    private TextView smallAction(String title,Runnable action){TextView t=text(title,13,COLOR_ACCENT,Typeface.BOLD);t.setGravity(Gravity.CENTER);t.setPadding(dp(10),dp(8),dp(10),dp(8));t.setBackground(rounded(0xffe7f0ff,12));t.setOnClickListener(v->action.run());t.setFocusable(true);return t;}
    private View heading(String title,String right,Runnable click){LinearLayout r=row();View accent=new View(this);accent.setBackground(gradient(0xff16c6eb,COLOR_ACCENT,4));r.addView(accent,new LinearLayout.LayoutParams(dp(4),dp(19)));TextView t=text(title,19,COLOR_TEXT,Typeface.BOLD);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1f);lp.leftMargin=dp(8);r.addView(t,lp);if(right!=null)r.addView(smallAction(right,click));return r;}
    private ImageView iconAction(String glyph,String description,Runnable run){ImageView v=new ImageView(this);v.setImageDrawable(new HomeGlyph(glyph,COLOR_TEXT));v.setPadding(dp(10),dp(10),dp(10),dp(10));v.setBackground(rounded(Color.WHITE,13));v.setContentDescription(description);v.setFocusable(true);v.setLayoutParams(new LinearLayout.LayoutParams(dp(42),dp(42)));v.setOnClickListener(w->run.run());return v;}
    private View header(){
        LinearLayout h=row();ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.ic_launcher);h.addView(logo,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout copy=vertical();copy.addView(text("S-Tool",27,COLOR_TEXT,Typeface.BOLD));copy.addView(text("广告净化与增强工具",12,COLOR_SUBTEXT,Typeface.NORMAL));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1f);lp.leftMargin=dp(10);h.addView(copy,lp);
        h.addView(iconAction("search","搜索应用",()->{showPage(1);appSearch.requestFocus();android.view.inputmethod.InputMethodManager imm=(android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);if(imm!=null)imm.showSoftInput(appSearch,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);}));
        LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(dp(42),dp(42));rp.leftMargin=dp(8);h.addView(iconAction("settings","设置",()->showPage(3)),rp);return h;
    }
    private View buildHomePage(){
        ScrollView s=pageScroll();LinearLayout body=pageBody(s);body.addView(header());
        LinearLayout hero=vertical();hero.setPadding(dp(17),dp(17),dp(17),dp(17));hero.setBackground(gradient(0xfffafdff,0xffc9e5ff,22));
        LinearLayout upper=row();LinearLayout copy=vertical();homeState=text("",22,COLOR_TEXT,Typeface.BOLD);copy.addView(homeState);homeScope=text("",13,COLOR_SUBTEXT,Typeface.NORMAL);copy.addView(homeScope,topMargin(dp(5)));weight(upper,copy);
        ImageView shield=new ImageView(this);shield.setImageDrawable(new HomeGlyph("shield",COLOR_ACCENT));shield.setPadding(dp(9),dp(9),dp(9),dp(9));shield.setBackground(gradient(0xffd9efff,0xffb7d9ff,23));upper.addView(shield,new LinearLayout.LayoutParams(dp(70),dp(70)));hero.addView(upper);
        LinearLayout metrics=row();homeEnabled=text("0",28,COLOR_ACCENT,Typeface.BOLD);homeBlocked=text("0",28,COLOR_ACCENT,Typeface.BOLD);weight(metrics,metric("已配置应用",homeEnabled));weight(metrics,metric("今日已记录处理",homeBlocked));hero.addView(metrics,topMargin(dp(15)));hero.setOnClickListener(v->showPage(2));body.addView(hero,topMargin(dp(15)));
        LinearLayout enabled=card();enabled.addView(heading("已启用应用","全部应用",()->showPage(1)));homeEnabledHeading=text("",12,COLOR_SUBTEXT,Typeface.NORMAL);enabled.addView(homeEnabledHeading,topMargin(dp(6)));enabledTiles=vertical();enabled.addView(enabledTiles,topMargin(dp(10)));body.addView(enabled,topMargin(dp(13)));
        body.addView(heading("广告净化",null,null),topMargin(dp(19)));
        LinearLayout adQuick=card();adQuick.addView(linkRow("shield","批量普通去广告","选择多个应用，一次配置七项功能",()->openBatchAds()));
        adQuick.addView(linkRow("chart","广告运行诊断","区分实际处理、SDK 接口匹配及奖励回调",()->showPage(2)));body.addView(adQuick,topMargin(dp(10)));
        body.addView(heading("快捷功能",null,null),topMargin(dp(19)));dashboardShortcuts=vertical();body.addView(dashboardShortcuts,topMargin(dp(10)));
        body.addView(heading("更多功能",null,null),topMargin(dp(19)));LinearLayout more=card();
        more.addView(linkRow("shield","隐私增强","六类独立保护，按应用设置",()->showPage(3)));
        more.addView(linkRow("location","定位保护","阻断原生定位入口",()->openAppSelector(FeatureRegistry.UNIVERSAL_LOCATION)));
        more.addView(linkRow("chart","广告与通知统计","查看实际记录",()->showPage(2)));
        more.addView(linkRow("apps","应用断网","Root 防火墙 · 按应用控制联网",()->openNetworkFirewall()));
        more.addView(linkRow("apps","应用管理","管理所有应用及专项功能",()->showPage(1)));
        body.addView(more,topMargin(dp(10)));return s;
    }
    private LinearLayout metric(String title,TextView number){LinearLayout c=vertical();c.addView(text(title,12,COLOR_SUBTEXT,Typeface.NORMAL));c.addView(number,topMargin(dp(3)));return c;}
    private View linkRow(String glyph,String title,String detail,Runnable run){LinearLayout r=row();r.setPadding(0,dp(9),0,dp(9));ImageView icon=new ImageView(this);icon.setImageDrawable(new HomeGlyph(glyph,COLOR_ACCENT));icon.setPadding(dp(8),dp(8),dp(8),dp(8));icon.setBackground(rounded(0xffeaf2ff,12));r.addView(icon,new LinearLayout.LayoutParams(dp(40),dp(40)));LinearLayout copy=vertical();copy.addView(text(title,15,COLOR_TEXT,Typeface.BOLD));copy.addView(text(detail,12,COLOR_SUBTEXT,Typeface.NORMAL),topMargin(dp(3)));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1f);lp.leftMargin=dp(10);r.addView(copy,lp);r.addView(text("›",25,COLOR_SUBTEXT,Typeface.NORMAL));r.setOnClickListener(v->run.run());r.setFocusable(true);return r;}
    private View buildAppsPage(){
        appsScroll=pageScroll();LinearLayout body=pageBody(appsScroll);body.setFocusableInTouchMode(true);
        body.addView(text("应用管理",26,COLOR_TEXT,Typeface.BOLD));body.addView(text("已启用应用自动置顶 · 逐 App 管理",13,COLOR_SUBTEXT,Typeface.NORMAL),topMargin(dp(5)));
        appSearch=new EditText(this);appSearch.setSingleLine(true);appSearch.setTextSize(14);appSearch.setHint("搜索应用名称或包名");appSearch.setBackground(rounded(Color.WHITE,14));appSearch.setPadding(dp(15),dp(12),dp(15),dp(12));body.addView(appSearch,topMargin(dp(12)));
        appSearch.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int c){appPageLimit=60;uiHandler.removeCallbacks(searchRefresh);uiHandler.postDelayed(searchRefresh,150);}public void afterTextChanged(Editable e){}});
        showSystemApps=new CheckBox(this);showSystemApps.setText("显示未启用的系统应用");showSystemApps.setTextSize(12);showSystemApps.setTextColor(COLOR_SUBTEXT);showSystemApps.setOnCheckedChangeListener((v,c)->{appPageLimit=60;renderApps();});body.addView(showSystemApps);
        LinearLayout filters=row();String[] filterNames={"全部","已启用","未启用","已断网"};
        for(int i=0;i<filterNames.length;i++){final int which=i;TextView chip=smallAction(filterNames[i],()->{appFilter=which;appPageLimit=60;updateAppFilters();renderApps();});appFilters[i]=chip;weight(filters,chip);}
        body.addView(filters,topMargin(dp(6)));
        body.addView(smallAction("批量普通去广告",()->openBatchAds()),topMargin(dp(6)));
        firewallListAction=smallAction("核对断网规则",()->checkFirewallList());
        body.addView(firewallListAction,topMargin(dp(5)));updateAppFilters();
        appsHeading=text("",13,COLOR_SUBTEXT,Typeface.NORMAL);body.addView(appsHeading);appDirectory=vertical();body.addView(appDirectory,topMargin(dp(6)));
        body.requestFocus();return appsScroll;
    }
    private View buildStatsPage(){ScrollView s=pageScroll();LinearLayout b=pageBody(s);b.addView(text("统计与运行状态",26,COLOR_TEXT,Typeface.BOLD));b.addView(text("仅统计已记录的本地事件，不代表全部广告或提示。",12,COLOR_SUBTEXT,Typeface.NORMAL),topMargin(dp(5)));statsDirectory=vertical();b.addView(statsDirectory,topMargin(dp(12)));b.addView(buildStatusCard(),topMargin(dp(13)));return s;}
    private View buildSettingsPage(){
        ScrollView s=pageScroll();LinearLayout body=pageBody(s);body.addView(text("设置",26,COLOR_TEXT,Typeface.BOLD));body.addView(text("S-Tool "+getVersion(getPackageName())+" · 保留原有配置",13,COLOR_SUBTEXT,Typeface.NORMAL),topMargin(dp(5)));body.addView(heading("通用保护与功能",null,null),topMargin(dp(18)));
        for(String cap:FeatureRegistry.universalCapabilities())if(cap.startsWith(FeatureRegistry.UNIVERSAL_TOOLS+".")&&!FeatureRegistry.UNIVERSAL_REWARDED_CLOSE.equals(cap)&&!FeatureRegistry.UNIVERSAL_AD_DIAGNOSTICS.equals(cap))body.addView(buildUniversalMenuCard(cap,FeatureRegistry.universalCapabilityTitle(cap),FeatureRegistry.universalCapabilitySummary(cap)),topMargin(dp(8)));
        body.addView(heading("激励广告与诊断",null,null),topMargin(dp(18)));
        for(String cap:new String[]{FeatureRegistry.UNIVERSAL_REWARDED_CLOSE,FeatureRegistry.UNIVERSAL_AD_DIAGNOSTICS})body.addView(buildUniversalMenuCard(cap,FeatureRegistry.universalCapabilityTitle(cap),FeatureRegistry.universalCapabilitySummary(cap)),topMargin(dp(8)));
        body.addView(heading("隐私保护",null,null),topMargin(dp(18)));
        for(String cap:FeatureRegistry.universalCapabilities())if(!cap.startsWith(FeatureRegistry.UNIVERSAL_TOOLS+"."))body.addView(buildUniversalMenuCard(cap,FeatureRegistry.universalCapabilityTitle(cap),FeatureRegistry.universalCapabilitySummary(cap)),topMargin(dp(8)));
        body.addView(linkRow("shield","应用断网","独立 Root 防火墙",()->openNetworkFirewall()),topMargin(dp(10)));
        body.addView(heading("配置备份与恢复",null,null),topMargin(dp(18)));
        body.addView(linkRow("settings","导出功能配置","本地备份功能开关与逐 APP 选择",()->chooseConfigBackup(true)),topMargin(dp(8)));
        body.addView(linkRow("settings","导入功能配置","校验文件并预览变更后合并",()->chooseConfigBackup(false)),topMargin(dp(8)));
        body.addView(heading("批量配置",null,null),topMargin(dp(18)));body.addView(buildQuickActions(),topMargin(dp(8)));body.addView(text("修改配置后，请彻底结束目标 App 进程再打开；取消配置不会擅自移除 LSPosed 作用域。",12,COLOR_SUBTEXT,Typeface.NORMAL),topMargin(dp(12)));return s;
    }
    private void chooseConfigBackup(boolean export){
        if(backupBusy)return;
        if(!export&&!crossProcessAvailable){Toast.makeText(this,"配置桥不可用，暂不能恢复",Toast.LENGTH_LONG).show();return;}
        Intent i=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(export?"text/plain":"*/*");
        if(export)i.putExtra(Intent.EXTRA_TITLE,"S-Tool-config-"+new java.text.SimpleDateFormat("yyyyMMdd-HHmmss",Locale.ROOT).format(new Date())+".txt");
        try{startActivityForResult(i,export?BACKUP_EXPORT:BACKUP_IMPORT);}
        catch(Exception ex){Toast.makeText(this,"无法打开系统文件选择器",Toast.LENGTH_LONG).show();}
    }
    @Override protected void onActivityResult(int request,int result,Intent intent){
        super.onActivityResult(request,result,intent);
        if(request!=BACKUP_EXPORT&&request!=BACKUP_IMPORT)return;
        if(result!=RESULT_OK||intent==null||intent.getData()==null||backupBusy)return;
        final android.net.Uri uri=intent.getData();
        if(!"content".equals(uri.getScheme())){Toast.makeText(this,"仅支持系统文档 URI",Toast.LENGTH_LONG).show();return;}
        backupBusy=true;final boolean export=request==BACKUP_EXPORT;
        final Map<String,?> current=preferences.getAll();
        new Thread(()->{
            Map<String,Boolean> imported=null;String error=null;int count=0;
            try{
                if(export){
                    Map<String,Boolean> settings=ConfigBackupPolicy.snapshot(current);byte[] bytes=ConfigBackupPolicy.encode(settings);
                    try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                        if(out==null)throw new java.io.IOException("无法打开文件");out.write(bytes);out.flush();
                    }
                    count=settings.size();
                }else{
                    try(java.io.InputStream in=getContentResolver().openInputStream(uri)){
                        if(in==null)throw new java.io.IOException("无法打开文件");
                        java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;
                        while((n=in.read(buffer))!=-1){if(n==0||out.size()+n>ConfigBackupPolicy.MAX_BYTES)throw new java.io.IOException("文件读取异常或过大");out.write(buffer,0,n);}
                        imported=ConfigBackupPolicy.decode(out.toByteArray());
                    }
                }
            }catch(Exception ex){error=ex instanceof IllegalArgumentException?ex.getMessage():"文件读写失败";}
            final Map<String,Boolean> restored=imported;final String failure=error;final int saved=count;
            runOnUiThread(()->{
                backupBusy=false;if(isFinishing()||isDestroyed())return;
                if(failure!=null){Toast.makeText(this,failure,Toast.LENGTH_LONG).show();return;}
                if(export)Toast.makeText(this,"已导出 "+saved+" 项功能配置",Toast.LENGTH_LONG).show();
                else previewConfigRestore(restored);
            });
        },"S-Tool-ConfigBackup").start();
    }
    private RestoreScopePolicy.Result restoreScopeImpact(Map<String,?> before,Map<String,Boolean> delta){
        reloadInstalledApps();Set<String> installed=new HashSet<>(),scope=new HashSet<>();
        boolean connected=ScopeServiceBridge.isConnected();
        for(ApplicationInfo a:installedApps){installed.add(a.packageName);if(connected&&ScopeServiceBridge.isInScope(a.packageName))scope.add(a.packageName);}
        return RestoreScopePolicy.compare(before,delta,installed,scope,connected);
    }
    private String restoreScopeSummary(RestoreScopePolicy.Result r){
        StringBuilder b=new StringBuilder("实际生效配置变化涉及 ").append(r.changed.size()).append(" 个应用。\n待 Scope ").append(r.pending.size()).append(" · 未连接/无法核对 ").append(r.unknown.size()).append(" · 当前不可见或未安装 ").append(r.missing.size()).append("。");
        int count=0;for(String pkg:r.pending){if(count++>=5){b.append("\n其余待授权应用请到应用管理查看。");break;}b.append("\n待授权：").append(appLabels.getOrDefault(pkg,pkg));}
        return b.toString();
    }
    private void previewConfigRestore(Map<String,Boolean> imported){
        Map<String,?> before=preferences.getAll();
        Map<String,Boolean> changes=ConfigBackupPolicy.changes(before,imported);
        if(changes.isEmpty()){Toast.makeText(this,"备份与当前配置一致，无需恢复",Toast.LENGTH_LONG).show();return;}
        int enabled=0;for(boolean value:changes.values())if(value)enabled++;
        StringBuilder message=new StringBuilder("文件包含 ").append(imported.size()).append(" 项，实际变更 ").append(changes.size()).append(" 项（开启 ").append(enabled).append("，关闭 ").append(changes.size()-enabled).append("）。\n全局/专项开关变更 ").append(ConfigBackupPolicy.globalChanges(changes)).append(" 项；逐应用变更涉及 ").append(ConfigBackupPolicy.affectedPackages(changes).size()).append(" 个包。\n\n");
        int shown=0;for(Map.Entry<String,Boolean> item:changes.entrySet()){
            if(shown++>=12){message.append("其余 ").append(changes.size()-12).append(" 项变更未展开。\n");break;}
            message.append(item.getKey()).append(item.getValue()?"：开启":"：关闭").append('\n');
        }
        message.append("\n").append(restoreScopeSummary(restoreScopeImpact(before,changes))).append("\n");
        message.append("\n合并恢复：未包含的配置保留。全局开关可能影响其他应用；不会申请或移除 Scope、修改断网、短信内容、统计或迁移标记。请重启目标 APP。");
        new AlertDialog.Builder(this).setTitle("确认恢复功能配置？").setMessage(message.toString()).setNegativeButton("取消",null).setPositiveButton("确认恢复",(d,w)->{
            if(!crossProcessAvailable)return;
            Map<String,?> latest=preferences.getAll();
            if(!changes.equals(ConfigBackupPolicy.changes(latest,imported))){previewConfigRestore(imported);return;}
            RestoreScopePolicy.Result impact=restoreScopeImpact(latest,changes);
            SharedPreferences.Editor edit=preferences.edit();
            for(Map.Entry<String,Boolean> item:changes.entrySet())edit.putBoolean(item.getKey(),item.getValue());
            boolean ok=edit.putLong(FeaturePrefs.KEY_LAST_CHANGED_AT,System.currentTimeMillis()).commit();
            refreshSummary();refreshUniversalMenuStatuses();refreshSmsNotificationStatus();
            if(ok)new AlertDialog.Builder(this).setTitle("配置已恢复").setMessage(restoreScopeSummary(impact)+"\n\n不会自动申请或移除 Scope。请重启涉及的目标 APP；配置变更不代表 Hook 已注入或广告已处理。").setPositiveButton("关闭",null).show();
            else Toast.makeText(this,"保存失败，请核对当前配置",Toast.LENGTH_LONG).show();
        }).show();
    }
    private void reloadInstalledApps(){
        try{
            List<ApplicationInfo> next=new ArrayList<>();Map<String,String> labels=new HashMap<>();
            for(ApplicationInfo info:getPackageManager().getInstalledApplications(0)){
                String pkg=info.packageName;
                if(pkg==null||pkg.equals(getPackageName())||pkg.equals("android")||pkg.equals("com.android.systemui")||pkg.equals("com.android.settings"))continue;
                next.add(info);String label=pkg;
                try{CharSequence l=info.loadLabel(getPackageManager());if(l!=null)label=l.toString();}catch(Throwable ignored){}
                labels.put(pkg,label);
            }
            installedApps.clear();installedApps.addAll(next);appLabels.clear();appLabels.putAll(labels);
            appIcons.keySet().retainAll(labels.keySet());
        }catch(Throwable ignored){}
    }
    private List<HomeAppPolicy.App> allConfiguredApps(){return allConfiguredApps(preferences.getAll());}
    private List<HomeAppPolicy.App> allConfiguredApps(Map<String,?> values){List<HomeAppPolicy.App> list=new ArrayList<>();for(ApplicationInfo a:installedApps)list.add(new HomeAppPolicy.App(a.packageName,appLabels.getOrDefault(a.packageName,a.packageName),(a.flags&ApplicationInfo.FLAG_SYSTEM)!=0,HomeAppPolicy.count(values,a.packageName),RootNetworkFirewall.verifiedBlocked(this,a)));return list;}
    private ImageView appIcon(String pkg,int size){
        ImageView iv=new ImageView(this);try{Drawable.ConstantState cs=appIcons.get(pkg);Drawable d=cs==null?getPackageManager().getApplicationIcon(pkg):cs.newDrawable(getResources());if(cs==null&&d.getConstantState()!=null)appIcons.put(pkg,d.getConstantState());iv.setImageDrawable(d);}catch(Throwable t){iv.setImageDrawable(new HomeGlyph("apps",COLOR_ACCENT));}iv.setScaleType(ImageView.ScaleType.FIT_CENTER);iv.setLayoutParams(new LinearLayout.LayoutParams(dp(size),dp(size)));return iv;
    }
    private void refreshDashboard(){
        if(!uiBuilt||rendering)return;rendering=true;
        try{
            Map<String,?> values=preferences.getAll();List<HomeAppPolicy.App> all=HomeAppPolicy.sorted(allConfiguredApps(values),true,"");int enabled=0,pending=0;
            for(HomeAppPolicy.App a:all)if(a.active()){enabled++;if(a.count>0&&!ScopeServiceBridge.isInScope(a.pkg))pending++;}
            boolean connected=ScopeServiceBridge.isConnected();homeState.setText(!crossProcessAvailable?"配置桥不可用":connected?"LSPosed 已连接":"LSPosed 未连接");homeState.setTextColor(crossProcessAvailable&&connected?COLOR_TEXT:COLOR_WARN);
            homeScope.setText(!crossProcessAvailable?"请检查跨进程配置桥":!connected?"已配置不等于已注入":pending==0?"当前配置均在 Scope":"配置桥可用 · "+pending+" 个应用待 Scope");homeEnabled.setText(String.valueOf(enabled));
            List<AdRuntimeStats.TodayEntry> daily=AdRuntimeStats.todayEntries(this);long[] totals=AdRuntimeStats.totals(daily);homeBlocked.setText(String.valueOf(totals[1]+totals[2]));homeEnabledHeading.setText(enabled==0?"暂无已启用应用，前往应用管理添加":"共 "+enabled+" 个 · 已配置或已核对断网优先展示");
            enabledTiles.removeAllViews();LinearLayout tileRow=null;int shown=0,columns=getResources().getConfiguration().screenWidthDp>=560?5:4;
            for(HomeAppPolicy.App a:all){if(!a.active()||shown>=columns*2)continue;if(shown%columns==0){tileRow=row();enabledTiles.addView(tileRow,topMargin(dp(6)));}
                LinearLayout tile=vertical();tile.setGravity(Gravity.CENTER);tile.setPadding(dp(2),dp(8),dp(2),dp(8));tile.setBackground(rounded(0xfff2f7ff,13));tile.addView(appIcon(a.pkg,42));TextView name=text(a.label,12,COLOR_TEXT,Typeface.BOLD);name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);name.setGravity(Gravity.CENTER);tile.addView(name,topMargin(dp(6)));
                TextView status=text(a.blocked?"断网·上次核对":connected&&a.count>0&&!ScopeServiceBridge.isInScope(a.pkg)?"待 Scope":"已配置",10,a.blocked||connected&&a.count>0&&!ScopeServiceBridge.isInScope(a.pkg)?COLOR_WARN:COLOR_OK,Typeface.BOLD);status.setGravity(Gravity.CENTER);tile.addView(status,topMargin(dp(4)));tile.setContentDescription(a.label+"，"+status.getText());tile.setOnClickListener(v->openAppDetail(a.pkg));tile.setFocusable(true);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1f);lp.setMargins(dp(3),0,dp(3),0);tileRow.addView(tile,lp);shown++;}
            if(tileRow!=null&&shown%columns!=0)for(int i=shown%columns;i<columns;i++)tileRow.addView(new View(this),new LinearLayout.LayoutParams(0,1,1f));
            if(shown==0)enabledTiles.addView(smallAction("选择应用",()->showPage(1)));
            renderShortcuts(values);if(currentPage==1){renderApps(all,values);}if(currentPage==2)renderStats(totals,daily);
        }finally{rendering=false;}
    }
    private void renderShortcuts(Map<String,?> prefs){
        dashboardShortcuts.removeAllViews();String[] caps={FeatureRegistry.UNIVERSAL_SPLASH_SKIP,FeatureRegistry.UNIVERSAL_MARKETING_POPUP,FeatureRegistry.UNIVERSAL_NOTIFICATION_PROMPT,"tiktok"};String[] titles={"开屏广告跳过","营销弹窗关闭","通知引导屏蔽","TikTok 推荐流"};String[] glyphs={"skip","popup","bell","video"};int[] colors={0xff7957e8,0xffed8b24,0xff1875e8,0xffe94c79};
        for(int i=0;i<4;i+=2){LinearLayout r=row();for(int j=i;j<i+2;j++){final String cap=caps[j];LinearLayout c=card();c.setPadding(dp(12),dp(12),dp(12),dp(12));ImageView icon=new ImageView(this);icon.setImageDrawable(new HomeGlyph(glyphs[j],colors[j]));icon.setPadding(dp(8),dp(8),dp(8),dp(8));icon.setBackground(rounded((colors[j]&0xffffff)|0x18000000,12));c.addView(icon,new LinearLayout.LayoutParams(dp(39),dp(39)));c.addView(text(titles[j],14,COLOR_TEXT,Typeface.BOLD),topMargin(dp(7)));
            int selected=0;boolean on;if("tiktok".equals(cap)){on=appLabels.containsKey("com.zhiliaoapp.musically")&&HomeAppPolicy.enabled(prefs,"tiktok")&&(HomeAppPolicy.enabled(prefs,"tiktok.feed_ads")||HomeAppPolicy.enabled(prefs,"tiktok.paid_promotion")||HomeAppPolicy.enabled(prefs,"tiktok.preload_ads"));}
            else{on=AppConfigPolicy.globalEnabled(prefs,cap);for(ApplicationInfo a:installedApps)if(HomeAppPolicy.universalEnabled(prefs,cap,a.packageName))selected++;}
            c.addView(text(on?("tiktok".equals(cap)?"已配置":"已配置 "+selected+" 个"):"未开启或未安装",12,on?COLOR_OK:COLOR_SUBTEXT,Typeface.NORMAL),topMargin(dp(5)));c.setOnClickListener(v->{if("tiktok".equals(cap))openFeature("tiktok");else openAppSelector(cap);});c.setFocusable(true);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1f);if(j%2==1)lp.leftMargin=dp(9);r.addView(c,lp);}dashboardShortcuts.addView(r,topMargin(dp(i==0?0:9)));}
    }
    private int appPageLimit=60,appFilter,pendingAppScroll=-1;
    private boolean firewallChecking;
    private TextView firewallListAction;
    private static final java.util.concurrent.ExecutorService FIREWALL_LIST_WORK=java.util.concurrent.Executors.newSingleThreadExecutor();
    private final TextView[] appFilters=new TextView[4];
    private void updateAppFilters(){
        for(int i=0;i<4;i++)if(appFilters[i]!=null){appFilters[i].setBackground(rounded(i==appFilter?COLOR_ACCENT:0xffe7f0ff,12));appFilters[i].setTextColor(i==appFilter?Color.WHITE:COLOR_ACCENT);}
        if(firewallListAction!=null){firewallListAction.setVisibility(appFilter==3?View.VISIBLE:View.GONE);firewallListAction.setEnabled(!firewallChecking);firewallListAction.setText(firewallChecking?"正在核对规则…":"核对断网规则");}
    }
    private void checkFirewallList(){
        if(firewallChecking)return;firewallChecking=true;updateAppFilters();
        FIREWALL_LIST_WORK.execute(()->{
            String error=null;
            try{RootNetworkFirewall.inspect();}catch(Exception e){error=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
            final String failure=error;
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                firewallChecking=false;updateAppFilters();refreshSummary();
                if(failure!=null)Toast.makeText(this,"核对失败："+failure,Toast.LENGTH_LONG).show();
            });
        });
    }
    private void renderApps(){
        Map<String,?> values=preferences.getAll();renderApps(allConfiguredApps(values),values);
    }
    private void renderApps(List<HomeAppPolicy.App> all,Map<String,?> values){
        uiHandler.removeCallbacks(searchRefresh);
        if(appDirectory==null||appSearch==null)return;
        int oldY=pendingAppScroll>=0?pendingAppScroll:appsScroll.getScrollY();
        List<HomeAppPolicy.App> apps=HomeAppPolicy.sorted(all,showSystemApps!=null&&showSystemApps.isChecked(),appSearch.getText().toString());
        apps.removeIf(a->appFilter==1&&!a.active()||appFilter==2&&a.active()||appFilter==3&&!a.blocked);
        appDirectory.removeAllViews();int enabled=0;for(HomeAppPolicy.App a:apps)if(a.active())enabled++;
        appsHeading.setText("已启用 "+enabled+" · 当前符合 "+apps.size()+" 个应用"+(appFilter==3?(RootNetworkFirewall.cached()==null?"（尚未核对）":"（上次核对）"):""));
        int n=0;boolean otherHeading=false;
        for(HomeAppPolicy.App a:apps){
            if(n>=Math.max(appPageLimit,enabled))break;
            if(!a.active()&&!otherHeading){appDirectory.addView(text("其他应用",13,COLOR_SUBTEXT,Typeface.BOLD),topMargin(dp(12)));otherHeading=true;}
            LinearLayout r=row();r.setPadding(dp(12),dp(10),dp(12),dp(10));r.setBackground(rounded(Color.WHITE,13));r.addView(appIcon(a.pkg,38));LinearLayout copy=vertical();
            TextView label=text(a.label,15,COLOR_TEXT,Typeface.BOLD);label.setSingleLine();label.setEllipsize(TextUtils.TruncateAt.END);copy.addView(label);
            String sub=a.count>0?a.count+" 项已配置"+(ScopeServiceBridge.isConnected()&&!ScopeServiceBridge.isInScope(a.pkg)?" · 待 Scope":""):a.pkg;
            TextView desc=text(sub,11,COLOR_SUBTEXT,Typeface.NORMAL);desc.setSingleLine();desc.setEllipsize(TextUtils.TruncateAt.END);copy.addView(desc,topMargin(dp(3)));
            List<String> tags=new ArrayList<>(AppConfigPolicy.labels(values,a.pkg));if(a.blocked)tags.add(0,"断网·上次核对");
            if(!tags.isEmpty()){TextView tag=text(String.join("  ·  ",tags),11,a.blocked?COLOR_WARN:COLOR_OK,Typeface.NORMAL);tag.setMaxLines(2);tag.setEllipsize(TextUtils.TruncateAt.END);copy.addView(tag,topMargin(dp(4)));}
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1f);lp.leftMargin=dp(11);r.addView(copy,lp);r.addView(text("›",22,COLOR_ACCENT,Typeface.BOLD));r.setOnClickListener(v->openAppDetail(a.pkg));r.setFocusable(true);appDirectory.addView(r,topMargin(dp(5)));n++;
        }
        if(n==0)appDirectory.addView(text(appFilter==3?"暂无已核对的断网应用，可点上方核对规则":"没有符合条件的应用",13,COLOR_SUBTEXT,Typeface.NORMAL),topMargin(dp(8)));
        if(n<apps.size()){final int count=enabled;appDirectory.addView(smallAction("显示更多应用（剩余 "+(apps.size()-n)+"）",()->{appPageLimit=Math.max(appPageLimit,count)+60;renderApps();}),topMargin(dp(10)));}
        appsScroll.post(()->{if(currentPage==1){appsScroll.scrollTo(0,oldY);if(pendingAppScroll==oldY)pendingAppScroll=-1;}});
    }
    private Set<String> batchEligible(){
        Set<String> eligible=new HashSet<>();
        for(ApplicationInfo app:installedApps)if((app.flags&ApplicationInfo.FLAG_SYSTEM)==0&&(app.flags&ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)==0&&!OrdinaryAdPreset.capabilities(app.packageName).isEmpty())eligible.add(app.packageName);
        return eligible;
    }
    private void openBatchAds(){
        if(!crossProcessAvailable){Toast.makeText(this,"配置桥不可用",Toast.LENGTH_SHORT).show();return;}
        reloadInstalledApps();
        Set<String> eligible=batchEligible();List<HomeAppPolicy.App> apps=HomeAppPolicy.sorted(allConfiguredApps(),false,"");
        apps.removeIf(a->!eligible.contains(a.pkg));
        if(apps.isEmpty()){Toast.makeText(this,"没有可批量配置的第三方应用",Toast.LENGTH_SHORT).show();return;}
        Map<String,?> snapshot=preferences.getAll();
        CharSequence[] labels=new CharSequence[apps.size()];
        for(int i=0;i<apps.size();i++){HomeAppPolicy.App a=apps.get(i);labels[i]=a.label+" · "+OrdinaryAdPreset.selected(snapshot,a.pkg)+"/7";}
        Set<String> picked=new java.util.LinkedHashSet<>();
        AlertDialog dlg=new AlertDialog.Builder(this).setTitle("选择应用（最多 "+BatchAdPolicy.MAX+" 个）")
                .setMultiChoiceItems(labels,null,(dialog,which,on)->{
                    String pkg=apps.get(which).pkg;
                    if(on){if(picked.size()>=BatchAdPolicy.MAX){((AlertDialog)dialog).getListView().setItemChecked(which,false);Toast.makeText(this,"最多选择 "+BatchAdPolicy.MAX+" 个",Toast.LENGTH_SHORT).show();}else picked.add(pkg);}
                    else picked.remove(pkg);
                }).setNegativeButton("取消",null).setPositiveButton("开启普通去广告",(dialog,w)->confirmBatchAds(new ArrayList<>(picked),true))
                .setNeutralButton("关闭普通去广告",(dialog,w)->confirmBatchAds(new ArrayList<>(picked),false)).create();
        dlg.show();
    }
    private void confirmBatchAds(List<String> picked,boolean on){
        if(picked.isEmpty()){Toast.makeText(this,"请先选择应用",Toast.LENGTH_SHORT).show();return;}
        String message="只修改所选 "+picked.size()+" 个 APP 的七项普通广告设置。"+(on?"含实验功能；必要时启用全局开关，可能恢复其他已选择的 APP。":"保留全局开关和其他 APP。")+" 激励、隐私、专项和断网配置不变。配置后需重启目标 APP。";
        new AlertDialog.Builder(this).setTitle(on?"批量开启？":"批量关闭？").setMessage(message).setNegativeButton("取消",null)
                .setPositiveButton("确认",(d,w)->applyBatchAds(picked,on)).show();
    }
    private void applyBatchAds(List<String> picked,boolean on){
        if(!crossProcessAvailable)return;
        reloadInstalledApps();
        try{
            Map<String,Boolean> changes=BatchAdPolicy.changes(preferences.getAll(),picked,batchEligible(),on,true);
            SharedPreferences.Editor e=preferences.edit();
            for(Map.Entry<String,Boolean> item:changes.entrySet())e.putBoolean(item.getKey(),item.getValue());
            boolean ok=e.putLong(FeaturePrefs.KEY_LAST_CHANGED_AT,System.currentTimeMillis()).commit();
            refreshSummary();refreshUniversalMenuStatuses();
            Toast.makeText(this,ok?"已保存 "+picked.size()+" 个 APP，请重启目标应用":"配置保存失败",Toast.LENGTH_SHORT).show();
            if(ok&&on){
                List<String> missing=new ArrayList<>();for(String pkg:picked)if(!ScopeServiceBridge.isInScope(pkg))missing.add(pkg);
                if(!missing.isEmpty()&&ScopeServiceBridge.isConnected())new AlertDialog.Builder(this).setTitle("申请 LSPosed Scope？").setMessage("所选应用中 "+missing.size()+" 个尚未授权。仅申请这些应用，不移除已有 Scope。").setNegativeButton("稍后",null).setPositiveButton("申请",(d,w)->ScopeServiceBridge.requestScopes(missing,(pkg,state,msg)->runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())refreshSummary();}))).show();
                else if(!missing.isEmpty())Toast.makeText(this,"LSPosed 未连接，请手动授权 Scope",Toast.LENGTH_LONG).show();
            }
        }catch(IllegalArgumentException ex){Toast.makeText(this,"应用列表已变化，请重新选择",Toast.LENGTH_LONG).show();}
    }
    private void openFeature(String id){
        FeatureRegistry.Feature f=FeatureRegistry.findFeature(id);
        if(f!=null)for(String pkg:f.packages)if(appLabels.containsKey(pkg)){openAppDetail(pkg);return;}
        Toast.makeText(this,"目标应用未安装",Toast.LENGTH_SHORT).show();
    }
    private void openNetworkFirewall(){startActivity(new Intent(this,NetworkFirewallActivity.class));}
    private void openAppDetail(String pkg){
        Intent i=new Intent(this,AppConfigActivity.class);i.putExtra(AppConfigActivity.EXTRA_PACKAGE,pkg);startActivity(i);
    }
    private void renderStats(long[] totals,List<AdRuntimeStats.TodayEntry> entries){
        statsDirectory.removeAllViews();LinearLayout c=card();c.addView(text("今日已记录事件",18,COLOR_TEXT,Typeface.BOLD));LinearLayout metrics=row();weight(metrics,metric("确认控件消失",text(String.valueOf(totals[1]),27,COLOR_ACCENT,Typeface.BOLD)));weight(metrics,metric("过滤事件",text(String.valueOf(totals[2]),27,COLOR_ACCENT,Typeface.BOLD)));c.addView(metrics,topMargin(dp(12)));c.addView(text("请求 "+totals[0]+" 次 · 回退 "+totals[3]+" 次",13,COLOR_SUBTEXT,Typeface.NORMAL),topMargin(dp(9)));statsDirectory.addView(c);
        AdStatsSnapshot snap=AdRuntimeStats.snapshot(this);
        LinearLayout storage=card();storage.addView(text("统计存储管理",18,COLOR_TEXT,Typeface.BOLD));
        storage.addView(text("仅清理独立广告统计，不影响应用设置。",12,COLOR_SUBTEXT,Typeface.NORMAL),topMargin(dp(8)));
        storage.addView(smallAction("清理旧统计",()->confirmClearAdStats(false)),topMargin(dp(6)));
        storage.addView(smallAction("清空全部广告统计",()->confirmClearAdStats(true)),topMargin(dp(6)));
        statsDirectory.addView(storage,topMargin(dp(8)));
        LinearLayout sdk=card();sdk.addView(text("广告 SDK 运行诊断",18,COLOR_TEXT,Typeface.BOLD));
        sdk.addView(text("今日识别/回调记录涉及 "+snap.packages().size()+" 个应用 · SDK 展示 "+snap.sdkTotal("shown")+" · 奖励回调 "+(snap.sdkTotal("reward_event")+snap.admobRewardTotal())+" · 退出 "+snap.sdkTotal("hidden")+" · 回退 "+snap.sdkTotal("adapter_fallback"),12,COLOR_SUBTEXT,Typeface.NORMAL),topMargin(dp(8)));
        sdk.addView(text("SDK 回调单独统计，不等于奖励到账或广告屏蔽成功。",12,COLOR_SUBTEXT,Typeface.NORMAL),topMargin(dp(5)));
        sdk.addView(smallAction("查看各 APP SDK 诊断",()->showSdkDiagnostics()),topMargin(dp(8)));statsDirectory.addView(sdk,topMargin(dp(8)));
        for(AdRuntimeStats.TodayEntry entry:entries){LinearLayout v=card();LinearLayout r=row();r.addView(appIcon(entry.pkg,32));TextView label=text(appLabels.getOrDefault(entry.pkg,entry.pkg),15,COLOR_TEXT,Typeface.BOLD);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1f);lp.leftMargin=dp(8);r.addView(label,lp);v.addView(r);String name=FeatureRegistry.universalCapabilityTitle(entry.feature);if(name.equals(entry.feature)){if(entry.feature.equals("taobao.cold_splash"))name="淘宝冷启动";else if(entry.feature.equals("taobao.warm_splash"))name="淘宝热启动";else if(entry.feature.equals("tiktok.feed_ads"))name="TikTok 推荐流";else{FeatureRegistry.Feature f=FeatureRegistry.findFeature(entry.feature);if(f!=null)name=f.title;}}v.addView(text(name,13,COLOR_TEXT,Typeface.BOLD),topMargin(dp(6)));v.addView(text(AdRuntimeStats.summary(snap,entry.pkg,entry.feature),12,COLOR_SUBTEXT,Typeface.NORMAL),topMargin(dp(5)));statsDirectory.addView(v,topMargin(dp(8)));}
        if(entries.isEmpty())statsDirectory.addView(text("暂无今日统计记录。",13,COLOR_SUBTEXT,Typeface.NORMAL),topMargin(dp(10)));
    }

    private void confirmClearAdStats(boolean all){
        int keys=all?AdRuntimeStats.storageEntries(this):AdRuntimeStats.expiredEntries(this);
        new AlertDialog.Builder(this).setTitle(all?"清空全部广告统计？":"清理旧统计？")
                .setMessage("当前符合清理条件的统计键："+keys+"。"+(all?"删除本地广告计数和接口诊断记录，不修改功能开关、Scope 或断网。正在运行的 APP 仍可能提交新统计。":"仅删除早于今天的计数键，保留今天的数据与历史接口标签。不会修改应用配置。"))
                .setNegativeButton("取消",null).setPositiveButton("确认",(d,w)->{
                    boolean ok=all?AdRuntimeStats.clearAll(this):AdRuntimeStats.clearExpired(this);
                    Toast.makeText(this,ok?"统计清理完成":"统计清理失败",Toast.LENGTH_SHORT).show();refreshSummary();
                }).show();
    }
    private void showSdkDiagnostics(){
        AdStatsSnapshot s=AdRuntimeStats.snapshot(this);List<String> pkgs=new ArrayList<>(s.packages());
        if(pkgs.isEmpty()){new AlertDialog.Builder(this).setTitle("SDK 诊断").setMessage("今日暂无 SDK 记录。请在目标 APP 开启相应功能并重启。").setPositiveButton("关闭",null).show();return;}
        CharSequence[] labels=new CharSequence[pkgs.size()];
        for(int i=0;i<pkgs.size();i++){String pkg=pkgs.get(i);labels[i]=appLabels.getOrDefault(pkg,pkg)+" · "+s.sdkObserved(pkg)+" 类";}
        new AlertDialog.Builder(this).setTitle("选择应用").setItems(labels,(d,w)->{
            String pkg=pkgs.get(w);AdStatsSnapshot current=AdRuntimeStats.snapshot(this);StringBuilder body=new StringBuilder();
            for(String[] sdk:AdSdkDetector.SDK)body.append(sdk[1]).append("：").append(current.sdkSummary(pkg,sdk[0])).append("\n\n");
            new AlertDialog.Builder(this).setTitle(appLabels.getOrDefault(pkg,pkg)).setMessage(body.toString().trim()).setPositiveButton("关闭",null).show();
        }).setNegativeButton("关闭",null).show();
    }

    private View buildUniversalMenuCard(
            String capabilityId,
            String titleValue,
            String summaryValue
    ) {
        LinearLayout card = card();

        LinearLayout row =
                new LinearLayout(this);
        row.setOrientation(
                LinearLayout.HORIZONTAL
        );
        row.setGravity(
                Gravity.CENTER_VERTICAL
        );

        LinearLayout copy = vertical();

        TextView title = text(
                titleValue,
                17,
                COLOR_TEXT,
                Typeface.BOLD
        );
        copy.addView(title);

        TextView status = text(
                "",
                12,
                COLOR_SUBTEXT,
                Typeface.NORMAL
        );
        copy.addView(
                status,
                topMargin(dp(3))
        );

        universalMenuStatusViews.put(
                capabilityId,
                status
        );

        TextView summary = text(
                summaryValue,
                12,
                COLOR_SUBTEXT,
                Typeface.NORMAL
        );
        copy.addView(
                summary,
                topMargin(dp(6))
        );

        row.addView(
                copy,
                new LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f
                )
        );

        TextView arrow = text(
                "›",
                28,
                COLOR_ACCENT,
                Typeface.NORMAL
        );
        row.addView(arrow);

        card.addView(row);
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(
                view -> openAppSelector(
                        capabilityId
                )
        );

        return card;
    }

    private void openAppSelector(
            String capabilityId
    ) {
        Intent intent =
                new Intent(
                        this,
                        AppSelectorActivity.class
                );

        intent.putExtra(
                AppSelectorActivity.EXTRA_CAPABILITY_ID,
                capabilityId
        );

        startActivity(intent);
    }

    private void refreshUniversalMenuStatuses() {
        for (String capabilityId
                : FeatureRegistry.universalCapabilities()) {
            updateUniversalMenuStatus(
                    capabilityId,
                    universalMenuStatusViews.get(
                            capabilityId
                    )
            );
        }
    }

    private void updateUniversalMenuStatus(
            String capabilityId,
            TextView view
    ) {
        if (view == null) {
            return;
        }

        boolean enabled =
                FeaturePrefs.isEnabled(
                        preferences,
                        capabilityId
                );

        int selected = 0;

        for (Map.Entry<String, ?>
                entry
                : preferences.getAll()
                .entrySet()) {
            if (FeatureRegistry.isUniversalAppKey(
                    capabilityId,
                    entry.getKey()
            )
                    && Boolean.TRUE.equals(
                    entry.getValue()
            )) {
                selected++;
            }
        }

        view.setText(
                (enabled
                        ? "已开启"
                        : "已关闭")
                        + " · 已选择 "
                        + selected
                        + " 个 App"
        );

        view.setTextColor(
                enabled
                        ? COLOR_OK
                        : COLOR_SUBTEXT
        );
    }

    private View buildStatusCard() {
        LinearLayout card = card();

        TextView header = text(
                "运行状态",
                18,
                COLOR_TEXT,
                Typeface.BOLD
        );
        card.addView(header);

        configStatus = text(
                "",
                14,
                COLOR_SUBTEXT,
                Typeface.NORMAL
        );
        card.addView(
                configStatus,
                topMargin(dp(12))
        );

        enabledSummary = text(
                "",
                14,
                COLOR_SUBTEXT,
                Typeface.NORMAL
        );
        card.addView(
                enabledSummary,
                topMargin(dp(8))
        );

        installedSummary = text(
                "",
                14,
                COLOR_SUBTEXT,
                Typeface.NORMAL
        );
        card.addView(
                installedSummary,
                topMargin(dp(8))
        );

        injectionSummary = text(
                "",
                14,
                COLOR_SUBTEXT,
                Typeface.NORMAL
        );
        card.addView(
                injectionSummary,
                topMargin(dp(8))
        );

        changedSummary = text(
                "",
                13,
                COLOR_SUBTEXT,
                Typeface.NORMAL
        );
        card.addView(
                changedSummary,
                topMargin(dp(8))
        );

        Button clearInjection =
                actionButton("清除注入记录");

        clearInjection.setOnClickListener(
                view -> {
                    InjectionStatus.clearAll(
                            this
                    );
                    refreshSummary();

                    Toast.makeText(
                            this,
                            "已清除注入记录",
                            Toast.LENGTH_SHORT
                    ).show();
                }
        );

        card.addView(
                clearInjection,
                topMargin(dp(10))
        );

        if (!crossProcessAvailable) {
            TextView warning = text(
                    "配置桥自检失败。请确认 S Tool 已正常安装后重新打开；"
                            + "目标 App 内仍会回退到旧 XSharedPreferences 或默认开启。",
                    13,
                    COLOR_WARN,
                    Typeface.BOLD
            );

            warning.setLineSpacing(
                    0,
                    1.15f
            );

            card.addView(
                    warning,
                    topMargin(dp(12))
            );
        }

        return card;
    }

    private View buildQuickActions() {
        LinearLayout row =
                new LinearLayout(this);

        row.setOrientation(
                LinearLayout.HORIZONTAL
        );

        Button enableAll =
                actionButton("全部开启");
        Button disableAll =
                actionButton("全部关闭");
        Button reset =
                actionButton("恢复默认");

        enableAll.setEnabled(
                crossProcessAvailable
        );
        disableAll.setEnabled(
                crossProcessAvailable
        );
        reset.setEnabled(
                crossProcessAvailable
        );

        enableAll.setOnClickListener(
                view -> new AlertDialog.Builder(this).setTitle("全部开启").setMessage("开启所有功能开关，保留原有应用选择。").setNegativeButton("取消",null).setPositiveButton("确认",(dialog,which)->setAllFeatures(true)).show()
        );

        disableAll.setOnClickListener(
                view -> new AlertDialog.Builder(this).setTitle("全部关闭").setMessage("关闭所有功能开关，保留原有应用选择。").setNegativeButton("取消",null).setPositiveButton("确认",(dialog,which)->setAllFeatures(false)).show()
        );

        reset.setOnClickListener(
                view -> new AlertDialog.Builder(this).setTitle("恢复默认").setMessage("将清除自定义功能开关与逐应用选择，确定恢复？").setNegativeButton("取消",null).setPositiveButton("确认",(dialog,which)->resetDefaults()).show()
        );

        row.addView(
                enableAll,
                weightedButtonParams(
                        1f,
                        0
                )
        );

        row.addView(
                disableAll,
                weightedButtonParams(
                        1f,
                        dp(8)
                )
        );

        row.addView(
                reset,
                weightedButtonParams(
                        1f,
                        dp(8)
                )
        );

        return row;
    }

    private View buildFeatureCard(
            FeatureRegistry.Feature feature
    ) {
        LinearLayout card = card();

        LinearLayout firstRow =
                new LinearLayout(this);

        firstRow.setOrientation(
                LinearLayout.HORIZONTAL
        );
        firstRow.setGravity(
                Gravity.CENTER_VERTICAL
        );

        LinearLayout nameColumn = vertical();

        TextView title = text(
                feature.title,
                17,
                COLOR_TEXT,
                Typeface.BOLD
        );
        nameColumn.addView(title);

        TextView target = text(
                buildTargetStatus(feature),
                12,
                COLOR_SUBTEXT,
                Typeface.NORMAL
        );

        nameColumn.addView(
                target,
                topMargin(dp(3))
        );

        targetStatusViews.put(
                feature.id,
                target
        );

        target.setOnClickListener(
                view -> requestFeatureScope(
                        feature
                )
        );

        firstRow.addView(
                nameColumn,
                new LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f
                )
        );

        Switch masterSwitch =
                createSwitch(
                        feature.id,
                        FeaturePrefs.isEnabled(
                                preferences,
                                feature.id
                        )
                );

        masterSwitch.setOnCheckedChangeListener(
                (buttonView, isChecked) -> {
                    if (updatingSwitches) {
                        return;
                    }

                    saveSwitch(
                            feature.id,
                            isChecked
                    );

                    updateChildSwitchStates(
                            feature
                    );
                    updateUniversalAppSwitchStates();
                    updateSubSummary(
                            feature
                    );
                    updateUniversalAppSummary();
                    refreshSummary();
                }
        );

        firstRow.addView(masterSwitch);
        card.addView(firstRow);

        TextView summary = text(
                feature.summary,
                13,
                COLOR_SUBTEXT,
                Typeface.NORMAL
        );

        summary.setLineSpacing(
                0,
                1.12f
        );

        card.addView(
                summary,
                topMargin(dp(10))
        );

        if ("sms_sender".equals(feature.id)) {
            Button labels = actionButton("管理号码备注");
            labels.setOnClickListener(view -> openSmsSenderEditor());
            card.addView(labels, topMargin(dp(10)));
            TextView hint = text(
                    "仅修改 Google 信息会话列表显示；识别结果不是官方认证。"
                            + " 历史列表逐屏识别，添加备注后重启 Google 信息生效。",
                    12, COLOR_SUBTEXT, Typeface.NORMAL);
            card.addView(hint, topMargin(dp(6)));
        }

        if ("sms_code".equals(
                feature.id
        )) {
            smsNotificationStatus = text(
                    "",
                    12,
                    COLOR_SUBTEXT,
                    Typeface.BOLD
            );

            card.addView(
                    smsNotificationStatus,
                    topMargin(dp(10))
            );

            Button notificationAccess =
                    actionButton(
                            "通知读取权限"
                    );

            notificationAccess.setOnClickListener(
                    view -> openNotificationListenerSettings()
            );

            card.addView(
                    notificationAccess,
                    topMargin(dp(6))
            );

            refreshSmsNotificationStatus();
        }

        if (!feature.subFeatures.isEmpty()) {
            LinearLayout childContainer =
                    vertical();

            childContainer.setVisibility(
                    View.GONE
            );

            TextView subSummary = text(
                    "",
                    13,
                    COLOR_ACCENT,
                    Typeface.BOLD
            );

            subSummary.setPadding(
                    0,
                    dp(4),
                    0,
                    dp(2)
            );

            subContainers.put(
                    feature.id,
                    childContainer
            );
            subSummaryViews.put(
                    feature.id,
                    subSummary
            );

            subSummary.setOnClickListener(
                    view -> {
                        boolean expand =
                                childContainer
                                        .getVisibility()
                                        != View.VISIBLE;

                        childContainer.setVisibility(
                                expand
                                        ? View.VISIBLE
                                        : View.GONE
                        );

                        updateSubSummary(
                                feature
                        );
                    }
            );

            card.addView(
                    subSummary,
                    topMargin(dp(12))
            );

            for (FeatureRegistry.SubFeature subFeature
                    : feature.subFeatures) {
                childContainer.addView(
                        buildSubFeatureRow(
                                feature,
                                subFeature
                        ),
                        topMargin(dp(8))
                );
            }

            if (FeatureRegistry.UNIVERSAL_PRIVACY.equals(
                    feature.id
            )) {
                universalAppSummary = text(
                        "",
                        13,
                        COLOR_ACCENT,
                        Typeface.BOLD
                );

                childContainer.addView(
                        universalAppSummary,
                        topMargin(dp(14))
                );

                TextView appHint = text(
                        "每个 App 可分别选择定位保护和截图隐私；未选择的 App 不启用通用保护。",
                        12,
                        COLOR_SUBTEXT,
                        Typeface.NORMAL
                );

                childContainer.addView(
                        appHint,
                        topMargin(dp(5))
                );

                for (FeatureRegistry.TargetApp app
                        : FeatureRegistry.targetApps()) {
                    childContainer.addView(
                            buildUniversalAppRow(
                                    app
                            ),
                            topMargin(dp(8))
                    );
                }
            }

            card.addView(
                    childContainer,
                    topMargin(dp(2))
            );

            updateChildSwitchStates(
                    feature
            );
            updateUniversalAppSwitchStates();
            updateSubSummary(
                    feature
            );
            updateUniversalAppSummary();
        }

        return card;
    }

    private View buildSubFeatureRow(
            FeatureRegistry.Feature feature,
            FeatureRegistry.SubFeature subFeature
    ) {
        LinearLayout row =
                new LinearLayout(this);

        row.setOrientation(
                LinearLayout.HORIZONTAL
        );
        row.setGravity(
                Gravity.CENTER_VERTICAL
        );
        row.setPadding(
                dp(12),
                dp(10),
                dp(10),
                dp(10)
        );

        GradientDrawable background =
                new GradientDrawable();
        background.setColor(
                COLOR_SUBCARD
        );
        background.setCornerRadius(
                dp(11)
        );
        row.setBackground(background);

        LinearLayout copy = vertical();

        TextView title = text(
                subFeature.title,
                14,
                COLOR_TEXT,
                Typeface.BOLD
        );
        copy.addView(title);

        TextView summary = text(
                subFeature.summary,
                12,
                COLOR_SUBTEXT,
                Typeface.NORMAL
        );

        summary.setLineSpacing(
                0,
                1.10f
        );

        copy.addView(
                summary,
                topMargin(dp(3))
        );

        row.addView(
                copy,
                new LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f
                )
        );

        Switch childSwitch =
                createSwitch(
                        subFeature.id,
                        FeaturePrefs.isEnabled(
                                preferences,
                                subFeature.id
                        )
                );

        childSwitch.setEnabled(
                crossProcessAvailable
                        && FeaturePrefs.isEnabled(
                        preferences,
                        feature.id
                )
        );

        childSwitch.setOnCheckedChangeListener(
                (buttonView, isChecked) -> {
                    if (updatingSwitches) {
                        return;
                    }

                    saveSwitch(
                            subFeature.id,
                            isChecked
                    );

                    updateUniversalAppSwitchStates();
                    updateSubSummary(
                            feature
                    );
                    updateUniversalAppSummary();
                    refreshSummary();
                }
        );

        row.addView(childSwitch);

        return row;
    }

    private View buildUniversalAppRow(
            FeatureRegistry.TargetApp app
    ) {
        LinearLayout row =
                new LinearLayout(this);

        row.setOrientation(
                LinearLayout.HORIZONTAL
        );
        row.setGravity(
                Gravity.CENTER_VERTICAL
        );
        row.setPadding(
                dp(12),
                dp(9),
                dp(8),
                dp(9)
        );

        GradientDrawable background =
                new GradientDrawable();
        background.setColor(
                COLOR_SUBCARD
        );
        background.setCornerRadius(
                dp(11)
        );
        row.setBackground(background);

        LinearLayout copy = vertical();

        TextView title = text(
                app.title,
                14,
                COLOR_TEXT,
                Typeface.BOLD
        );
        copy.addView(title);

        TextView packageText = text(
                app.packageName,
                11,
                COLOR_SUBTEXT,
                Typeface.NORMAL
        );
        copy.addView(
                packageText,
                topMargin(dp(2))
        );

        row.addView(
                copy,
                new LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f
                )
        );

        LinearLayout controls = vertical();
        controls.setGravity(
                Gravity.END
        );

        String locationKey =
                FeatureRegistry.universalAppKey(
                        FeatureRegistry.UNIVERSAL_LOCATION,
                        app.packageName
                );

        Switch locationSwitch =
                createSwitch(
                        locationKey,
                        FeaturePrefs.isEnabled(
                                preferences,
                                locationKey
                        )
                );
        locationSwitch.setText(
                "定位"
        );
        locationSwitch.setTextSize(11);

        locationSwitch.setOnCheckedChangeListener(
                (buttonView, isChecked) -> {
                    if (updatingSwitches) {
                        return;
                    }

                    saveSwitch(
                            locationKey,
                            isChecked
                    );
                    updateUniversalAppSummary();
                }
        );

        controls.addView(
                locationSwitch
        );

        String screenshotKey =
                FeatureRegistry.universalAppKey(
                        FeatureRegistry.UNIVERSAL_SCREENSHOT,
                        app.packageName
                );

        Switch screenshotSwitch =
                createSwitch(
                        screenshotKey,
                        FeaturePrefs.isEnabled(
                                preferences,
                                screenshotKey
                        )
                );
        screenshotSwitch.setText(
                "截图"
        );
        screenshotSwitch.setTextSize(11);

        screenshotSwitch.setOnCheckedChangeListener(
                (buttonView, isChecked) -> {
                    if (updatingSwitches) {
                        return;
                    }

                    saveSwitch(
                            screenshotKey,
                            isChecked
                    );
                    updateUniversalAppSummary();
                }
        );

        controls.addView(
                screenshotSwitch
        );

        row.addView(
                controls
        );

        return row;
    }

    private void updateUniversalAppSwitchStates() {
        boolean parentEnabled =
                crossProcessAvailable
                        && FeaturePrefs.isEnabled(
                        preferences,
                        FeatureRegistry.UNIVERSAL_PRIVACY
                );

        boolean locationEnabled =
                parentEnabled
                        && FeaturePrefs.isEnabled(
                        preferences,
                        FeatureRegistry.UNIVERSAL_LOCATION
                );

        boolean screenshotEnabled =
                parentEnabled
                        && FeaturePrefs.isEnabled(
                        preferences,
                        FeatureRegistry.UNIVERSAL_SCREENSHOT
                );

        for (FeatureRegistry.TargetApp app
                : FeatureRegistry.targetApps()) {
            Switch location =
                    switches.get(
                            FeatureRegistry.universalAppKey(
                                    FeatureRegistry.UNIVERSAL_LOCATION,
                                    app.packageName
                            )
                    );

            if (location != null) {
                location.setEnabled(
                        locationEnabled
                );
            }

            Switch screenshot =
                    switches.get(
                            FeatureRegistry.universalAppKey(
                                    FeatureRegistry.UNIVERSAL_SCREENSHOT,
                                    app.packageName
                            )
                    );

            if (screenshot != null) {
                screenshot.setEnabled(
                        screenshotEnabled
                );
            }
        }
    }

    private void updateUniversalAppSummary() {
        if (universalAppSummary == null) {
            return;
        }

        int locationCount = 0;
        int screenshotCount = 0;

        for (FeatureRegistry.TargetApp app
                : FeatureRegistry.targetApps()) {
            String locationKey =
                    FeatureRegistry.universalAppKey(
                            FeatureRegistry.UNIVERSAL_LOCATION,
                            app.packageName
                    );
            String screenshotKey =
                    FeatureRegistry.universalAppKey(
                            FeatureRegistry.UNIVERSAL_SCREENSHOT,
                            app.packageName
                    );

            if (FeaturePrefs.isEnabled(
                    preferences,
                    locationKey
            )) {
                locationCount++;
            }

            if (FeaturePrefs.isEnabled(
                    preferences,
                    screenshotKey
            )) {
                screenshotCount++;
            }
        }

        universalAppSummary.setText(
                "作用应用 · 定位 "
                        + locationCount
                        + " · 截图 "
                        + screenshotCount
        );
    }

    private Switch createSwitch(
            String key,
            boolean checked
    ) {
        Switch toggle =
                new Switch(this);

        toggle.setChecked(checked);
        toggle.setEnabled(
                crossProcessAvailable
        );

        switches.put(
                key,
                toggle
        );

        return toggle;
    }

    private void saveSwitch(
            String key,
            boolean enabled
    ) {
        boolean saved =
                FeaturePrefs.setEnabled(
                        preferences,
                        key,
                        enabled
                );

        if (!saved) {
            Toast.makeText(
                    this,
                    "保存失败",
                    Toast.LENGTH_SHORT
            ).show();
        }
    }

    private void updateChildSwitchStates(
            FeatureRegistry.Feature feature
    ) {
        boolean masterEnabled =
                crossProcessAvailable
                        && FeaturePrefs.isEnabled(
                        preferences,
                        feature.id
                );

        for (FeatureRegistry.SubFeature subFeature
                : feature.subFeatures) {
            Switch child =
                    switches.get(
                            subFeature.id
                    );

            if (child != null) {
                child.setEnabled(
                        masterEnabled
                );
            }
        }
    }

    private void updateSubSummary(
            FeatureRegistry.Feature feature
    ) {
        TextView label =
                subSummaryViews.get(
                        feature.id
                );

        LinearLayout container =
                subContainers.get(
                        feature.id
                );

        if (label == null
                || container == null) {
            return;
        }

        int rawEnabled = 0;

        for (FeatureRegistry.SubFeature subFeature
                : feature.subFeatures) {
            if (FeaturePrefs.isEnabled(
                    preferences,
                    subFeature.id
            )) {
                rawEnabled++;
            }
        }

        boolean masterEnabled =
                FeaturePrefs.isEnabled(
                        preferences,
                        feature.id
                );

        boolean expanded =
                container.getVisibility()
                        == View.VISIBLE;

        String arrow =
                expanded ? " ▴" : " ▾";

        if (masterEnabled) {
            label.setText(
                    "子功能 "
                            + rawEnabled
                            + "/"
                            + feature.subFeatures.size()
                            + " 已开启 · 点击"
                            + (expanded
                            ? "收起"
                            : "展开")
                            + arrow
            );
        } else {
            label.setText(
                    "总开关已关闭 · 保留 "
                            + rawEnabled
                            + "/"
                            + feature.subFeatures.size()
                            + " 个子设置 · 点击"
                            + (expanded
                            ? "收起"
                            : "展开")
                            + arrow
            );
        }
    }

    private String buildTargetStatus(
            FeatureRegistry.Feature feature
    ) {
        if (feature.packages.isEmpty()) {
            return FeatureRegistry.UNIVERSAL_PRIVACY.equals(
                    feature.id
            )
                    ? "作用范围：下方已选择 App"
                    : "作用范围：当前 LSPosed Scope";
        }

        StringBuilder builder =
                new StringBuilder();

        int installed = 0;

        for (String packageName
                : feature.packages) {
            String version =
                    getVersion(
                            packageName
                    );

            if (version == null) {
                continue;
            }

            installed++;

            if (builder.length() > 0) {
                builder.append(" · ");
            }

            builder.append(
                    "已安装 "
            ).append(version);

            if (ScopeServiceBridge.isConnected()) {
                builder.append(
                        ScopeServiceBridge.isInScope(
                                packageName
                        )
                                ? " · Scope ✓"
                                : " · 待 Scope（点此申请）"
                );
            } else {
                builder.append(
                        " · Scope 服务未连接"
                );
            }

            long injectedAt =
                    InjectionStatus
                            .getLastInjectedAt(
                                    this,
                                    packageName
                            );

            if (injectedAt > 0L) {
                builder.append(
                        " · 已注入 "
                ).append(
                        DateFormat
                                .getTimeInstance(
                                        DateFormat.SHORT
                                )
                                .format(
                                        new Date(
                                                injectedAt
                                        )
                                )
                );
            } else {
                builder.append(
                        " · 尚无注入记录"
                );
            }

            if ("taobao".equals(feature.id)) {
                builder.append("\n冷启动：").append(AdRuntimeStats.summary(this,packageName,"taobao.cold_splash"));
                builder.append("\n热启动：").append(AdRuntimeStats.summary(this,packageName,"taobao.warm_splash"));
            } else if ("tiktok".equals(feature.id)) {
                builder.append("\n推荐流：").append(AdRuntimeStats.summary(this,packageName,"tiktok.feed_ads"));
            } else if ("hello".equals(feature.id) || "yingyongbao".equals(feature.id)) {
                builder.append("\n").append(AdRuntimeStats.summary(this,packageName,feature.id));
            }
            long failureAt =
                    HookStatus.getFailureAt(
                            this,
                            packageName,
                            feature.id
                    );

            if (failureAt > 0L) {
                String failureSummary =
                        HookStatus.getFailureSummary(
                                this,
                                packageName,
                                feature.id
                        );

                builder.append(
                        " · ⚠ Hook失败"
                );

                if (failureSummary != null
                        && !failureSummary.trim().isEmpty()) {
                    builder.append(
                            "："
                    ).append(
                            failureSummary
                    );
                }
            }
        }

        if (installed == 0) {
            return feature.packages.size() == 1
                    ? "目标 App 未安装"
                    : "目标 App 均未安装";
        }

        if (installed
                < feature.packages.size()) {
            builder.append(" · ")
                    .append(installed)
                    .append("/")
                    .append(
                            feature.packages.size()
                    )
                    .append(" 个目标已安装");
        }

        return builder.toString();
    }

    private void requestFeatureScope(
            FeatureRegistry.Feature feature
    ) {
        if (feature == null
                || feature.packages.isEmpty()) {
            return;
        }

        java.util.ArrayList<String> missing =
                new java.util.ArrayList<>();

        for (String packageName
                : feature.packages) {
            if (getVersion(packageName) == null
                    || ScopeServiceBridge.isInScope(
                    packageName
            )) {
                continue;
            }

            missing.add(
                    packageName
            );
        }

        if (missing.isEmpty()) {
            Toast.makeText(
                    this,
                    "已在 LSPosed Scope",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        ScopeServiceBridge.requestScopes(
                missing,
                (packageName, state, message) ->
                        runOnUiThread(
                                () -> {
                                    refreshSummary();

                                    if (state
                                            == ScopeServiceBridge.RequestState.APPROVED) {
                                        Toast.makeText(
                                                this,
                                                "Scope 已批准："
                                                        + packageName,
                                                Toast.LENGTH_SHORT
                                        ).show();
                                    } else if (state
                                            == ScopeServiceBridge.RequestState.FAILED) {
                                        Toast.makeText(
                                                this,
                                                message == null
                                                        ? "Scope 请求失败"
                                                        : message,
                                                Toast.LENGTH_SHORT
                                        ).show();
                                    }
                                }
                        )
        );
    }

    private void openSmsSenderEditor() {
        LinearLayout fields = vertical();
        fields.setPadding(dp(20), dp(12), dp(20), dp(4));
        EditText number = new EditText(this);
        number.setSingleLine(true);
        number.setInputType(InputType.TYPE_CLASS_PHONE);
        number.setHint("短信号码，例如 106852811933180");
        fields.addView(number);
        EditText label = new EditText(this);
        label.setSingleLine(true);
        label.setHint("显示名称，留空可删除已有备注");
        fields.addView(label, topMargin(dp(8)));

        new AlertDialog.Builder(this)
                .setTitle("号码备注（优先于自动识别）")
                .setMessage("仅保存在本机 S-Tool。保存或删除后重新打开 Google 信息生效。")
                .setView(fields)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", (dialog, which) -> {
                    String sender = SmsSenderRecognizer.normalizeSender(
                            number.getText().toString());
                    String name = label.getText().toString().trim();
                    if (sender == null || (!name.isEmpty()
                            && !SmsSenderRecognizer.validName(name))) {
                        Toast.makeText(this, "号码或名称格式无效", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    SharedPreferences.Editor editor = preferences.edit();
                    String key = SmsSenderOverrides.PREFIX + sender;
                    if (name.isEmpty()) editor.remove(key);
                    else editor.putString(key, name);
                    editor.putLong(FeaturePrefs.KEY_LAST_CHANGED_AT,
                            System.currentTimeMillis());
                    Toast.makeText(this, editor.commit()
                            ? "保存成功，请重启 Google 信息" : "保存失败",
                            Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void openNotificationListenerSettings() {
        try {
            startActivity(
                    new Intent(
                            Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
                    )
            );
        } catch (Throwable throwable) {
            startActivity(
                    new Intent(
                            Settings.ACTION_SETTINGS
                    )
            );
        }
    }

    private void refreshSmsNotificationStatus() {
        if (smsNotificationStatus == null) {
            return;
        }

        boolean enabled =
                OtpNotificationAccess.isEnabled(
                        this
                );

        smsNotificationStatus.setText(
                enabled
                        ? "验证码 V2：✓ 通知监听已授权 · Google 信息 Hook 作为备用"
                        : "验证码 V2：⚠ 通知监听未授权 · 当前只剩 Google 信息备用通道"
        );

        smsNotificationStatus.setTextColor(
                enabled
                        ? COLOR_OK
                        : COLOR_WARN
        );
    }

    private String getVersion(
            String packageName
    ) {
        try {
            PackageInfo info =
                    getPackageManager()
                            .getPackageInfo(
                                    packageName,
                                    0
                            );

            String version =
                    info.versionName;

            if (version == null
                    || version.trim().isEmpty()) {
                return "版本未知";
            }

            return "v" + version;
        } catch (
                PackageManager.NameNotFoundException ignored
        ) {
            return null;
        }
    }

    private void refreshSummary() {
        int enabledModules = 0;
        int totalModules =
                FeatureRegistry
                        .all()
                        .size();

        int enabledSubFeatures = 0;
        int totalSubFeatures = 0;

        Set<String> targets =
                new HashSet<>();

        for (FeatureRegistry.Feature feature
                : FeatureRegistry.all()) {
            boolean universal =
                    FeatureRegistry.UNIVERSAL_PRIVACY.equals(
                            feature.id
                    );

            boolean masterEnabled =
                    FeaturePrefs.isEnabled(
                            preferences,
                            feature.id
                    );

            boolean anyUniversalEnabled =
                    false;

            for (FeatureRegistry.SubFeature subFeature
                    : feature.subFeatures) {
                totalSubFeatures++;

                boolean childEnabled =
                        FeaturePrefs.isEnabled(
                                preferences,
                                subFeature.id
                        );

                if (universal) {
                    if (childEnabled) {
                        enabledSubFeatures++;
                        anyUniversalEnabled =
                                true;
                    }
                } else if (masterEnabled
                        && childEnabled) {
                    enabledSubFeatures++;
                }
            }

            if (universal
                    ? anyUniversalEnabled
                    : masterEnabled) {
                enabledModules++;
            }

            targets.addAll(
                    feature.packages
            );

            updateSubSummary(
                    feature
            );
        }

        int installedTargets = 0;

        for (String packageName : targets) {
            if (getVersion(packageName)
                    != null) {
                installedTargets++;
            }
        }

        configStatus.setText(
                crossProcessAvailable
                        ? "跨进程配置桥：可用"
                        : "跨进程配置桥：不可用"
        );

        configStatus.setTextColor(
                crossProcessAvailable
                        ? COLOR_OK
                        : COLOR_WARN
        );

        String enabledText =
                String.format(
                        Locale.getDefault(),
                        "已启用模块：%d / %d",
                        enabledModules,
                        totalModules
                );

        if (totalSubFeatures > 0) {
            enabledText +=
                    String.format(
                            Locale.getDefault(),
                            " · 生效子功能：%d / %d",
                            enabledSubFeatures,
                            totalSubFeatures
                    );
        }

        enabledSummary.setText(
                enabledText
        );

        installedSummary.setText(
                String.format(
                        Locale.getDefault(),
                        "已安装目标：%d / %d",
                        installedTargets,
                        targets.size()
                )
        );

        int injectedTargets = 0;
        long latestInjection = 0L;
        String latestPackage = null;

        for (String packageName : targets) {
            long injectedAt =
                    InjectionStatus
                            .getLastInjectedAt(
                                    this,
                                    packageName
                            );

            if (injectedAt > 0L) {
                injectedTargets++;

                if (injectedAt > latestInjection) {
                    latestInjection =
                            injectedAt;
                    latestPackage =
                            packageName;
                }
            }
        }

        injectionSummary.setText(
                latestInjection <= 0L
                        ? "注入记录：暂无 · 打开目标 App 后更新"
                        : String.format(
                        Locale.getDefault(),
                        "已记录注入：%d 个 App · 最近 %s %s",
                        injectedTargets,
                        FeatureRegistry.titleForPackage(
                                latestPackage
                        ),
                        DateFormat
                                .getTimeInstance(
                                        DateFormat.SHORT
                                )
                                .format(
                                        new Date(
                                                latestInjection
                                        )
                                )
                )
        );

        injectionSummary.setTextColor(
                latestInjection > 0L
                        ? COLOR_OK
                        : COLOR_WARN
        );

        for (FeatureRegistry.Feature feature
                : FeatureRegistry.all()) {
            TextView targetView =
                    targetStatusViews.get(
                            feature.id
                    );

            if (targetView != null) {
                targetView.setText(
                        buildTargetStatus(
                                feature
                        )
                );
            }
        }

        long changedAt =
                preferences.getLong(
                        FeaturePrefs
                                .KEY_LAST_CHANGED_AT,
                        0L
                );

        changedSummary.setText(
                changedAt <= 0L
                        ? "配置修改：尚未修改"
                        : "最近修改："
                        + DateFormat
                        .getDateTimeInstance(
                                DateFormat.SHORT,
                                DateFormat.SHORT
                        )
                        .format(
                                new Date(
                                        changedAt
                                )
                        )
        );

        refreshUniversalMenuStatuses();
        refreshDashboard();
    }

    private void setAllFeatures(
            boolean enabled
    ) {
        SharedPreferences.Editor editor =
                preferences.edit();

        for (String key
                : FeatureRegistry
                .allPreferenceKeys()) {
            editor.putBoolean(
                    key,
                    enabled
            );
        }

        editor.putLong(
                FeaturePrefs
                        .KEY_LAST_CHANGED_AT,
                System.currentTimeMillis()
        );

        if (!editor.commit()) {
            Toast.makeText(
                    this,
                    "保存失败",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        updatingSwitches = true;

        try {
            for (Switch toggle
                    : switches.values()) {
                toggle.setChecked(
                        enabled
                );
            }
        } finally {
            updatingSwitches = false;
        }

        refreshChildSwitchStates();
        refreshSummary();
    }

    private void resetDefaults() {
        SharedPreferences.Editor editor =
                preferences.edit();

        for (String key
                : FeatureRegistry
                .allPreferenceKeys()) {
            editor.remove(key);
        }

        for (String key
                : preferences.getAll().keySet()) {
            if (FeatureRegistry.isUniversalAppKey(
                    key
            )) {
                editor.remove(key);
            }
        }

        editor.remove(
                "screenshot_privacy"
        );

        editor.putLong(
                FeaturePrefs
                        .KEY_LAST_CHANGED_AT,
                System.currentTimeMillis()
        );

        if (!editor.commit()) {
            Toast.makeText(
                    this,
                    "恢复失败",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        updatingSwitches = true;

        try {
            for (Map.Entry<String, Switch> entry
                    : switches.entrySet()) {
                entry.getValue().setChecked(
                        FeatureRegistry.defaultEnabled(
                                entry.getKey()
                        )
                );
            }
        } finally {
            updatingSwitches = false;
        }

        refreshChildSwitchStates();
        refreshSummary();

        Toast.makeText(
                this,
                "已恢复默认设置",
                Toast.LENGTH_SHORT
        ).show();
    }

    private void refreshChildSwitchStates() {
        for (FeatureRegistry.Feature feature
                : FeatureRegistry.all()) {
            updateChildSwitchStates(
                    feature
            );
        }

        updateUniversalAppSwitchStates();
        updateUniversalAppSummary();
    }

    private LinearLayout vertical() {
        LinearLayout layout =
                new LinearLayout(this);

        layout.setOrientation(
                LinearLayout.VERTICAL
        );

        return layout;
    }

    private LinearLayout card() {
        LinearLayout card = vertical();

        card.setPadding(
                dp(16),
                dp(15),
                dp(16),
                dp(15)
        );

        GradientDrawable background =
                new GradientDrawable();

        background.setColor(
                COLOR_CARD
        );
        background.setCornerRadius(
                dp(15)
        );
        background.setStroke(
                dp(1),
                Color.rgb(
                        232,
                        234,
                        238
                )
        );

        card.setBackground(
                background
        );

        return card;
    }

    private TextView sectionTitle(
            String value
    ) {
        return text(
                value,
                15,
                COLOR_SUBTEXT,
                Typeface.BOLD
        );
    }

    private TextView text(
            String value,
            int sp,
            int color,
            int style
    ) {
        TextView view =
                new TextView(this);

        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setTypeface(
                Typeface.DEFAULT,
                style
        );

        return view;
    }

    private Button actionButton(
            String value
    ) {
        Button button =
                new Button(this);

        button.setText(value);
        button.setTextSize(13);
        button.setAllCaps(false);
        button.setTextColor(
                COLOR_ACCENT
        );

        return button;
    }

    private LinearLayout.LayoutParams weightedButtonParams(
            float weight,
            int leftMargin
    ) {
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        0,
                        dp(48),
                        weight
                );

        params.leftMargin =
                leftMargin;

        return params;
    }

    private LinearLayout.LayoutParams wrapMatch() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
    }

    private LinearLayout.LayoutParams topMargin(
            int margin
    ) {
        LinearLayout.LayoutParams params =
                wrapMatch();

        params.topMargin =
                margin;

        return params;
    }

    private int dp(int value) {
        float density =
                getResources()
                        .getDisplayMetrics()
                        .density;

        return Math.round(
                value * density
        );
    }
}
