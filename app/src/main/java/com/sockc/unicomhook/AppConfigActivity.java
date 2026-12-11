package com.sockc.unicomhook;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class AppConfigActivity extends ToolActivity {
    static final String EXTRA_PACKAGE="app_package";
    private int BG,TEXT,BLUE,GRAY,GREEN,WARN;
    private static final ExecutorService WORK=Executors.newSingleThreadExecutor();
    private String pkg;
    private ApplicationInfo app;
    private SharedPreferences prefs;
    private boolean bridge,busy,updating,scopeListening;
    private ScrollView scroll;
    private LinearLayout body,networkCard;
    private TextView scope,counts,networkStatus;
    private Button scopeAction,restart,networkCheck,networkAction;
    private FirewallPolicy.Snapshot network;
    private String networkError;
    private final ScopeServiceBridge.ServiceListener scopeListener=()->runOnUiThread(()->{if(alive())updateSummary();});
    private final SharedPreferences.OnSharedPreferenceChangeListener prefListener=(p,k)->runOnUiThread(()->{if(alive()&&!updating)render();});
    private boolean alive(){return !isFinishing()&&!isDestroyed();}
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        BG=ToolUi.color(this,ToolUi.BG);TEXT=ToolUi.color(this,ToolUi.TEXT);BLUE=ToolUi.color(this,ToolUi.ACCENT);
        GRAY=ToolUi.color(this,ToolUi.MUTED);GREEN=ToolUi.color(this,ToolUi.SUCCESS);WARN=ToolUi.color(this,ToolUi.WARNING);
        pkg=getIntent().getStringExtra(EXTRA_PACKAGE);
        if(!AppConfigPolicy.validPackage(pkg)||pkg.equals(getPackageName())||pkg.equals("com.android.systemui")||pkg.equals("com.android.settings")){finish();return;}
        try{app=getPackageManager().getApplicationInfo(pkg,0);}catch(Exception e){finish();return;}
        FeaturePrefs.OpenResult opened=FeaturePrefs.open(this);prefs=opened.preferences;bridge=opened.crossProcessAvailable;
        ToolUi.window(this);
        scroll=new ScrollView(this);scroll.setFillViewport(true);body=column();body.setBackgroundColor(BG);body.setPadding(dp(ToolUi.PAGE_PADDING),dp(12),dp(ToolUi.PAGE_PADDING),dp(18));scroll.addView(body);setContentView(scroll);
        ScopeServiceBridge.initialize();render();
    }
    @Override protected void onResume(){
        super.onResume();if(prefs==null)return;
        prefs.registerOnSharedPreferenceChangeListener(prefListener);
        if(!scopeListening){ScopeServiceBridge.addListener(scopeListener);scopeListening=true;}
        ScopeServiceBridge.refreshScope();render();
        // Read rules on return only when this app already has known ownership,
        // or the user has previously requested a network inspection.
        if(!busy&&(network!=null||networkError!=null||RootNetworkFirewall.recordedOwner(this,app.uid,pkg)))checkNetwork();
    }
    @Override protected void onPause(){
        if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(prefListener);
        if(scopeListening){ScopeServiceBridge.removeListener(scopeListener);scopeListening=false;}
        super.onPause();
    }
    private void render(){
        if(body==null||prefs==null)return;int y=scroll.getScrollY();body.removeAllViews();Map<String,?> values=prefs.getAll();
        TextView back=text("‹ 返回应用",15,BLUE,true);back.setPadding(dp(4),dp(8),dp(4),dp(8));back.setMinHeight(dp(48));back.setGravity(Gravity.CENTER_VERTICAL);back.setBackground(ToolUi.ripple(this,Color.TRANSPARENT,10));back.setFocusable(true);back.setOnClickListener(v->finish());body.addView(back);
        LinearLayout header=card(),r=row();ImageView icon=new ImageView(this);
        try{icon.setImageDrawable(app.loadIcon(getPackageManager()));}catch(Exception ignored){}
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);r.addView(icon,new LinearLayout.LayoutParams(dp(46),dp(46)));LinearLayout copy=column();copy.addView(text(String.valueOf(app.loadLabel(getPackageManager())),20,TEXT,true));add(copy,text(pkg,11,GRAY,false),3);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(12);r.addView(copy,lp);header.addView(r);
        counts=text("",14,TEXT,true);scope=text("",12,GRAY,false);LinearLayout overview=column();overview.setPadding(dp(10),dp(8),dp(10),dp(8));overview.setBackground(ToolUi.rounded(this,ToolUi.TINT,11));overview.addView(counts);add(overview,scope,4);add(header,overview,10);
        LinearLayout actions=row();scopeAction=button("检查 / 申请 Scope");scopeAction.setOnClickListener(v->requestScope());restart=button("重启应用");restart.setOnClickListener(v->restartApp());
        ToolUi.addPair(actions,scopeAction,restart);add(header,actions,7);add(body,header,8);
        if(TemplatePolicy.eligible(pkg)){
            LinearLayout templates=ToolUi.group(this);
            ToolUi.addEntry(templates,ToolUi.entry(this,"apps","配置模板","保存当前配置 / 应用已有模板",()->startActivity(new Intent(this,TemplateActivity.class).putExtra(TemplateActivity.EXTRA_TARGET,pkg))).root);
            add(body,templates,8);
        }
        if(!bridge)add(body,text("配置桥不可用，暂不允许修改 Hook 开关。",13,WARN,true),8);
        List<FeatureRegistry.Feature> features=AppConfigPolicy.dedicated(pkg);
        if(!features.isEmpty()){
            add(body,ToolUi.heading(this,"专项增强"),16);
            for(FeatureRegistry.Feature f:features){
                LinearLayout c=card();boolean shared=AppConfigPolicy.shared(f);boolean master=HomeAppPolicy.enabled(values,f.id);
                add(c,switchRow(f.title+(f.subFeatures.isEmpty()?"":" · 总开关"),f.summary,master,bridge,(on)->changeDedicated(f,f.id,on)),0);
                if(shared)add(c,text("共用配置："+String.join("、",f.packages)+"。修改前需要确认。",12,WARN,false),5);
                for(FeatureRegistry.SubFeature s:f.subFeatures)add(c,switchRow(s.title,s.summary,HomeAppPolicy.enabled(values,s.id),bridge&&master,(on)->changeDedicated(f,s.id,on)),8);
                if("sms_sender".equals(f.id)){Button b=button("管理号码备注");b.setEnabled(bridge);b.setOnClickListener(v->editSender());add(c,b,5);}
                if("sms_code".equals(f.id)){Button b=button(OtpNotificationAccess.isEnabled(this)?"通知监听已授权 · 管理":"授权通知监听");b.setOnClickListener(v->{try{startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}catch(Exception e){startActivity(new Intent(Settings.ACTION_SETTINGS));}});add(c,b,5);}
                add(body,c,8);
            }
        }
        addCapabilities(values,"通用去广告",true);addRewardSettings(values);addCapabilities(values,"隐私保护",false);
        add(body,ToolUi.heading(this,"网络控制"),16);networkCard=card();networkStatus=text("",13,GRAY,false);networkCard.addView(networkStatus);
        LinearLayout networkButtons=row();networkCheck=button("核对规则");networkCheck.setOnClickListener(v->checkNetwork());networkAction=button("断网");networkAction.setOnClickListener(v->changeNetwork());ToolUi.addPair(networkButtons,networkCheck,networkAction);add(networkCard,networkButtons,6);add(body,networkCard,8);
        Button reset=button("恢复当前 APP 默认配置");ToolUi.styleButton(reset,true);reset.setEnabled(bridge);reset.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("恢复当前 APP 默认配置？").setMessage("只恢复此 APP 独有的专项开关及逐应用选择。共用专项、全局开关、号码备注、断网规则和 Scope 保持不变。").setNegativeButton("取消",null).setPositiveButton("恢复",(d,w)->resetApp()).show());add(body,reset,16);
        add(body,text("开关保存后立即更新配置界面。目标进程已缓存的 Hook 设置需重启 APP；断网规则独立于 LSPosed。",12,GRAY,false),8);
        updateSummary();updateNetwork();scroll.post(()->scroll.scrollTo(0,y));
    }
    private void addCapabilities(Map<String,?> values,String title,boolean tools){
        add(body,ToolUi.heading(this,title),16);LinearLayout c=card();
        AdStatsSnapshot stats=tools?AdRuntimeStats.snapshot(this):null;
        if(tools&&!OrdinaryAdPreset.capabilities(pkg).isEmpty()){
            int total=OrdinaryAdPreset.capabilities(pkg).size();
            int selected=OrdinaryAdPreset.selected(values,pkg),effective=OrdinaryAdPreset.effective(values,pkg);
            add(c,text("普通去广告 · 已选 "+selected+"/"+total+" · 生效配置 "+effective+"/"+total,13,TEXT,true),0);
            LinearLayout actions=row();
            Button all=button("一键开启普通去广告"),off=button("关闭普通去广告");
            all.setEnabled(bridge&&effective<total);off.setEnabled(bridge&&selected>0);
            all.setOnClickListener(v->changeOrdinaryPreset(true));off.setOnClickListener(v->changeOrdinaryPreset(false));
            ToolUi.addPair(actions,all,off);add(c,actions,4);
            add(c,text("仅批量设置下方普通广告项目；激励广告、通知引导、隐私、专项及断网保持独立。部分功能为实验性。",11,GRAY,false),4);
        }
        for(String cap:FeatureRegistry.universalCapabilities()){
            if(cap.startsWith(FeatureRegistry.UNIVERSAL_TOOLS+".")!=tools)continue;
            if(FeatureRegistry.UNIVERSAL_REWARDED_CLOSE.equals(cap)||FeatureRegistry.UNIVERSAL_AD_DIAGNOSTICS.equals(cap)
                    ||"com.airvoy.airvoy".equals(pkg)&&(FeatureRegistry.UNIVERSAL_AD_BANNER.equals(cap)||FeatureRegistry.UNIVERSAL_WEB_AD_FILTER.equals(cap)||FeatureRegistry.UNIVERSAL_ORDINARY_FULLSCREEN.equals(cap)||FeatureRegistry.UNIVERSAL_AD_NAV_GUARD.equals(cap)||FeatureRegistry.UNIVERSAL_NATIVE_AD.equals(cap)))continue;
            String key=FeatureRegistry.universalAppKey(cap,pkg);boolean selected=HomeAppPolicy.enabled(values,key),global=AppConfigPolicy.globalEnabled(values,cap);
            String summary=FeatureRegistry.universalCapabilitySummary(cap);
            if(!global)summary+=" · 全局已关闭"+(selected?"（保留本应用选择）":"");
            add(c,switchRow(FeatureRegistry.universalCapabilityTitle(cap),summary,selected,bridge,on->changeUniversal(cap,on)),4);
            if(tools&&selected&&OrdinaryAdPreset.capabilities(pkg).contains(cap)){
                int confirmed=stats.count(pkg,cap,"confirmed"),filtered=stats.count(pkg,cap,"filtered");
                int blocked=stats.count(pkg,cap,"store_blocked")+stats.count(pkg,cap,"apk_blocked");
                add(c,text("今日确认 "+confirmed+" · 过滤 "+filtered+(blocked>0?" · 跳转拦截 "+blocked:""),11,GRAY,false),2);
            }
            if(selected&&!global){Button enable=button("启用全局并应用本项");enable.setEnabled(bridge);enable.setOnClickListener(v->confirmGlobal(cap));add(c,enable,0);}
        }
        if(tools&&!OrdinaryAdPreset.capabilities(pkg).isEmpty()){
            Button detail=button("普通广告运行详情");
            detail.setOnClickListener(v->showOrdinaryDiagnostics());add(c,detail,6);
        }
        add(body,c,8);
    }
    private void showOrdinaryDiagnostics(){
        AdStatsSnapshot s=AdRuntimeStats.snapshot(this);StringBuilder report=new StringBuilder();
        for(String cap:OrdinaryAdPreset.capabilities(pkg)){
            report.append(FeatureRegistry.universalCapabilityTitle(cap)).append("：").append(AdRuntimeStats.summary(s,pkg,cap)).append("\n");
            if(FeatureRegistry.UNIVERSAL_SPLASH_SKIP.equals(cap))report.append("热启动确认 ").append(s.count(pkg,cap,"warm_confirmed")).append(" · 会话保护 ").append(s.count(pkg,cap,"protected_session")).append(" · 控件不明确 ").append(s.count(pkg,cap,"ambiguous_ui")).append("\n");
            if(FeatureRegistry.UNIVERSAL_AD_NAV_GUARD.equals(cap)){
                report.append("商店重定向拦截 ").append(s.count(pkg,cap,"store_blocked")).append(" · APK 重定向拦截 ").append(s.count(pkg,cap,"apk_blocked")).append("\n");
                report.append("原生商店启动调用 ").append(s.count(pkg,cap,"native_store_launch")).append(" · APK 启动调用 ").append(s.count(pkg,cap,"native_apk_launch")).append("\n");
                report.append("自动关闭尝试后的商店启动调用 ").append(s.count(pkg,cap,"post_close_store_launch")).append(" · APK 启动调用 ").append(s.count(pkg,cap,"post_close_apk_launch")).append("\n");
                report.append("启动调用仅诊断，不代表下载、安装或推广页已打开；不计入拦截。\n");
            }
            report.append("\n");
        }
        new AlertDialog.Builder(this).setTitle("普通广告运行详情").setMessage(report.length()==0?"当前应用不支持普通广告快捷配置。":report.toString().trim()).setPositiveButton("关闭",null).show();
    }
    private void addRewardSettings(Map<String,?> values){
        add(body,ToolUi.heading(this,"激励广告优化 · 实验"),16);
        LinearLayout c=card();
        if("com.airvoy.airvoy".equals(pkg)){add(c,text("Airvoy 专项开发暂停，本实验引擎不在此 APP 启动。",12,WARN,false),0);add(body,c,8);return;}
        for(String cap:new String[]{FeatureRegistry.UNIVERSAL_REWARDED_CLOSE,FeatureRegistry.UNIVERSAL_AD_DIAGNOSTICS}){
            String key=FeatureRegistry.universalAppKey(cap,pkg);boolean selected=HomeAppPolicy.enabled(values,key),global=AppConfigPolicy.globalEnabled(values,cap);
            add(c,switchRow(FeatureRegistry.universalCapabilityTitle(cap),FeatureRegistry.universalCapabilitySummary(cap)+(!global?" · 全局关闭":""),selected,bridge,on->changeUniversal(cap,on)),4);
            if(selected&&!global){Button enable=button("启用全局并应用本项");enable.setEnabled(bridge);enable.setOnClickListener(v->confirmGlobal(cap));add(c,enable,0);}
        }
        AdStatsSnapshot statusSnapshot=AdRuntimeStats.snapshot(this);
        add(c,text("今日 AdMob 奖励回调 "+statusSnapshot.count(pkg,FeatureRegistry.UNIVERSAL_REWARDED_CLOSE,"reward_event")+" 次",13,TEXT,true),8);
        add(c,text(AdRuntimeStats.summary(statusSnapshot,pkg,FeatureRegistry.UNIVERSAL_REWARDED_CLOSE),12,GRAY,false),4);
        int observed=statusSnapshot.sdkObserved(pkg);
        int matched=0,unsupported=0,processed=0;
        for(String cap:OrdinaryAdPreset.capabilities(pkg)){
            matched+=statusSnapshot.count(pkg,cap,"compatible")>0?1:0;
            unsupported+=statusSnapshot.count(pkg,cap,"unsupported")>0?1:0;
            processed+=statusSnapshot.count(pkg,cap,"confirmed")>0||statusSnapshot.count(pkg,cap,"filtered")>0?1:0;
        }
        String rewardCap=FeatureRegistry.UNIVERSAL_REWARDED_CLOSE,navCap=FeatureRegistry.UNIVERSAL_AD_NAV_GUARD;
        matched+=statusSnapshot.count(pkg,rewardCap,"compatible")>0?1:0;
        unsupported+=statusSnapshot.count(pkg,rewardCap,"unsupported")>0?1:0;
        processed+=statusSnapshot.count(pkg,rewardCap,"confirmed")>0?1:0;
        processed+=statusSnapshot.count(pkg,navCap,"store_blocked")>0||statusSnapshot.count(pkg,navCap,"apk_blocked")>0?1:0;
        add(c,text(AdProtectionPolicy.runtimeStatus(OrdinaryAdPreset.effective(values,pkg)>0||HomeAppPolicy.universalEnabled(values,FeatureRegistry.UNIVERSAL_REWARDED_CLOSE,pkg)||HomeAppPolicy.universalEnabled(values,FeatureRegistry.UNIVERSAL_AD_DIAGNOSTICS,pkg),ScopeServiceBridge.isInScope(pkg),ScopeServiceBridge.isConnected(),InjectionStatus.getLastInjectedAt(this,pkg),matched,unsupported,processed),12,GRAY,true),4);
        Button details=button("广告 SDK 诊断详情 · 今日识别/尝试 "+observed+" 类");
        details.setOnClickListener(v->{
            StringBuilder report=new StringBuilder();AdStatsSnapshot snapshot=AdRuntimeStats.snapshot(this);
            for(String[] sdk:AdSdkDetector.SDK)report.append(sdk[1]).append("：").append(snapshot.sdkSummary(pkg,sdk[0])).append("\n\n");
            new AlertDialog.Builder(this).setTitle("广告 SDK 运行诊断").setMessage(report.toString().trim()).setPositiveButton("关闭",null).show();
        });add(c,details,6);
        add(c,text("AdMob 实验性自动关闭；检测到其他广告 SDK 时保守停用。MAX、穿山甲、优量汇及快手支持实验性生命周期诊断；优量汇、快手额外记录明确广告点击回调。奖励回调不代表已到账；普通广告跳转保护为独立实验开关；激励广告不拦截商店或下载。",12,WARN,false),8);
        add(body,c,8);
    }
    interface Change{void set(boolean on);}
    private View switchRow(String title,String description,boolean checked,boolean enabled,Change change){
        LinearLayout r=row();r.setMinimumHeight(dp(56));r.setPadding(0,dp(6),0,dp(6));LinearLayout copy=column();copy.addView(text(title,15,TEXT,true));add(copy,text(description,12,GRAY,false),3);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMarginEnd(dp(12));r.addView(copy,p);Switch s=new Switch(this);ToolUi.styleSwitch(s);s.setChecked(checked);s.setEnabled(enabled);s.setContentDescription(title);r.addView(s);
        s.setOnCheckedChangeListener((v,on)->{if(!updating)change.set(on);});return r;
    }
    private void changeDedicated(FeatureRegistry.Feature f,String key,boolean on){
        Runnable apply=()->save(AppConfigPolicy.dedicatedChanges(pkg,f,key,on,true),on);
        if(AppConfigPolicy.shared(f))new AlertDialog.Builder(this).setTitle("修改共用专项？").setMessage("同时影响："+String.join("、",f.packages)).setNegativeButton("取消",(d,w)->render()).setPositiveButton("确认",(d,w)->apply.run()).setOnCancelListener(d->render()).show();
        else apply.run();
    }
    private void changeOrdinaryPreset(boolean on){
        if(!bridge)return;
        String message=on?"启用当前 APP 的全部普通通用广告功能（含实验功能）。若需打开全局开关，其他已选择相关功能的 APP 也可能恢复生效；不会修改其他 APP 的选择。":"仅关闭当前 APP 的普通通用广告选择；保留全局设置和其他应用配置。";
        new AlertDialog.Builder(this).setTitle(on?"开启普通去广告？":"关闭普通去广告？").setMessage(message)
                .setNegativeButton("取消",null).setPositiveButton("确认",(d,w)->save(OrdinaryAdPreset.changes(prefs.getAll(),pkg,on,true),on)).show();
    }
    private void changeUniversal(String cap,boolean on){
        if(on&&!AppConfigPolicy.globalEnabled(prefs.getAll(),cap)){confirmGlobal(cap);return;}
        save(AppConfigPolicy.universalChanges(prefs.getAll(),cap,pkg,on,false),on);
    }
    private void confirmGlobal(String cap){
        new AlertDialog.Builder(this).setTitle("启用全局功能？").setMessage("全局开关当前关闭。启用后，其他已选择此功能的 APP 也可能恢复生效；若通用功能总开关关闭，还会恢复其他已选择的通用功能。不会修改其他 APP 的选择。")
                .setNegativeButton("取消",(d,w)->render()).setPositiveButton("确认启用",(d,w)->save(AppConfigPolicy.universalChanges(prefs.getAll(),cap,pkg,true,true),true)).setOnCancelListener(d->render()).show();
    }
    private void save(Map<String,Boolean> changes,boolean on){
        if(!bridge){render();return;}updating=true;boolean ok;
        try{SharedPreferences.Editor e=prefs.edit();for(Map.Entry<String,Boolean> x:changes.entrySet())e.putBoolean(x.getKey(),x.getValue());ok=e.putLong(FeaturePrefs.KEY_LAST_CHANGED_AT,System.currentTimeMillis()).commit();}
        finally{updating=false;}
        render();if(!ok)toast("保存失败");else if(on&&HomeAppPolicy.count(prefs.getAll(),pkg)>0&&!ScopeServiceBridge.isInScope(pkg))requestScope();
    }
    private void resetApp(){
        updating=true;boolean ok;
        try{SharedPreferences.Editor e=prefs.edit();for(String key:AppConfigPolicy.resetKeys(pkg))e.remove(key);ok=e.putLong(FeaturePrefs.KEY_LAST_CHANGED_AT,System.currentTimeMillis()).commit();}
        finally{updating=false;}render();toast(ok?"已恢复独立配置，请重启目标 APP":"恢复失败");
    }
    private void requestScope(){
        if(ScopeServiceBridge.isInScope(pkg)){updateSummary();return;}
        if(!ScopeServiceBridge.isConnected()){toast("LSPosed 未连接，配置已保留，请手动授权");return;}
        if(ScopeServiceBridge.getRequestState(pkg)==ScopeServiceBridge.RequestState.REQUESTING)return;
        ScopeServiceBridge.requestScope(pkg,(name,state,message)->runOnUiThread(()->{if(alive()){updateSummary();if(state!=ScopeServiceBridge.RequestState.REQUESTING)toast(message==null?state.toString():message);}}));updateSummary();
    }
    private void updateSummary(){
        if(scope==null)return;int n=HomeAppPolicy.count(prefs.getAll(),pkg);
        long events=0;for(AdRuntimeStats.TodayEntry e:AdRuntimeStats.todayEntries(this))if(pkg.equals(e.pkg))events+=e.counts[1]+e.counts[2];
        counts.setText(n+" 项功能已配置 · 今日记录 "+events+" 次");
        boolean connected=ScopeServiceBridge.isConnected(),authorized=ScopeServiceBridge.isInScope(pkg);
        long last=InjectionStatus.getLastInjectedAt(this,pkg);
        ScopeServiceBridge.RequestState request=ScopeServiceBridge.getRequestState(pkg);
        String waiting=request==ScopeServiceBridge.RequestState.REQUESTING?"正在申请":request==ScopeServiceBridge.RequestState.DENIED?"申请被拒绝":request==ScopeServiceBridge.RequestState.TIMEOUT?"申请超时":request==ScopeServiceBridge.RequestState.FAILED?"申请失败":"待授权";
        scope.setText((!connected?"LSPosed 未连接":authorized?"Scope 已授权":"Scope "+waiting)+" · "+(last>0?"最近注入 "+java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(last)):"暂无注入记录"));
        scope.setTextColor(authorized?GREEN:WARN);scopeAction.setEnabled(!authorized&&ScopeServiceBridge.getRequestState(pkg)!=ScopeServiceBridge.RequestState.REQUESTING);
        restart.setEnabled(!busy&&RootNetworkFirewall.eligible(this,app)&&getPackageManager().getLaunchIntentForPackage(pkg)!=null);
    }
    private void checkNetwork(){runNetwork(()->RootNetworkFirewall.inspect(),false);}
    private FirewallUiPolicy.AppState currentNetworkState(){
        return new FirewallUiPolicy.ViewState(network,null).app(app.uid,
                RootNetworkFirewall.eligible(this,app),RootNetworkFirewall.owned(this,app.uid,pkg));
    }
    private void changeNetwork(){
        FirewallUiPolicy.AppState state=currentNetworkState();
        if(!new FirewallUiPolicy.ViewState(network,null).canChange(state,busy))return;
        if(state==FirewallUiPolicy.AppState.BLOCKED||state==FirewallUiPolicy.AppState.PARTIAL)
            runNetwork(()->RootNetworkFirewall.setForApp(getApplicationContext(),pkg,app.uid,false),false);
        else new AlertDialog.Builder(this).setTitle("禁止此 APP 联网？").setMessage("将拒绝本应用 UID 的 IPv4 / IPv6 出站 IP 流量。可能影响消息、同步和登录。").setNegativeButton("取消",null).setPositiveButton("断网",(d,w)->{
            if(!busy&&currentNetworkState()==FirewallUiPolicy.AppState.NO_RULE)
                runNetwork(()->RootNetworkFirewall.setForApp(getApplicationContext(),pkg,app.uid,true),false);
        }).show();
    }
    interface NetworkTask{FirewallPolicy.Snapshot call()throws Exception;}
    private void runNetwork(NetworkTask task,boolean launching){
        if(busy)return;busy=true;networkError=null;updateNetwork();updateSummary();
        WORK.execute(()->{FirewallPolicy.Snapshot result=null;String failure=null;try{result=task.call();}catch(Exception e){failure=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
            final FirewallPolicy.Snapshot next=result;final String error=failure;runOnUiThread(()->{if(!alive())return;busy=false;
                if(!launching){network=next;networkError=error;}else if(error!=null)toast("重启失败："+error);
                updateNetwork();updateSummary();
                if(launching&&error==null){Intent launch=getPackageManager().getLaunchIntentForPackage(pkg);if(launch!=null)try{startActivity(launch);}catch(Exception e){toast("已停止应用，但启动失败");}}
            });
        });
    }
    private void updateNetwork(){
        if(networkStatus==null)return;
        FirewallUiPolicy.AppState state=currentNetworkState();
        boolean enabled=new FirewallUiPolicy.ViewState(network,null).canChange(state,busy);
        boolean restore=state==FirewallUiPolicy.AppState.BLOCKED||state==FirewallUiPolicy.AppState.PARTIAL;
        String label;
        if(busy)label="正在执行 Root 操作…";
        else if(networkError!=null)label="核对失败：请重新核对或前往应用断网查看诊断";
        else switch(state){
            case BLOCKED:label="IPv4 / IPv6 规则已确认";break;
            case PARTIAL:label="部分规则、重复规则或优先级异常";break;
            case UNOWNED:label="规则归属不明，请使用防火墙总恢复";break;
            case PROTECTED:label="受保护应用：不允许修改网络规则";break;
            case NO_RULE:label="未设置 S-Tool 断网规则";break;
            default:label="规则尚未核对（点核对规则）";
        }
        networkStatus.setText(label);networkStatus.setTextColor(restore||state==FirewallUiPolicy.AppState.UNOWNED||networkError!=null?WARN:GRAY);
        networkCheck.setEnabled(!busy&&RootNetworkFirewall.eligible(this,app));
        networkAction.setText(enabled?(restore?"恢复联网":"断网"):"不可操作");
        ToolUi.styleButton(networkAction,enabled&&!restore);
        networkAction.setEnabled(enabled);
    }
    private void restartApp(){
        new AlertDialog.Builder(this).setTitle("重启目标 APP？").setMessage("使用 Root 强制停止当前 APP 并重新启动。未保存内容可能丢失。").setNegativeButton("取消",null).setPositiveButton("重启",(d,w)->runNetwork(()->{RootNetworkFirewall.restart(getApplicationContext(),pkg,app.uid);return null;},true)).show();
    }
    private void editSender(){
        LinearLayout fields=column();fields.setPadding(dp(20),dp(12),dp(20),dp(4));EditText number=new EditText(this);number.setSingleLine(true);number.setInputType(InputType.TYPE_CLASS_PHONE);number.setHint("短信号码");ToolUi.styleInput(number);fields.addView(number);EditText label=new EditText(this);label.setSingleLine(true);label.setHint("显示名称，留空删除");ToolUi.styleInput(label);add(fields,label,8);
        new AlertDialog.Builder(this).setTitle("号码备注").setMessage("仅保存在本机，保存后重启 Google 信息生效。").setView(fields).setNegativeButton("取消",null).setPositiveButton("保存",(d,w)->{String sender=SmsSenderRecognizer.normalizeSender(number.getText().toString()),name=label.getText().toString().trim();if(sender==null||!name.isEmpty()&&!SmsSenderRecognizer.validName(name)){toast("号码或名称格式无效");return;}SharedPreferences.Editor e=prefs.edit();String key=SmsSenderOverrides.PREFIX+sender;if(name.isEmpty())e.remove(key);else e.putString(key,name);toast(e.putLong(FeaturePrefs.KEY_LAST_CHANGED_AT,System.currentTimeMillis()).commit()?"已保存":"保存失败");}).show();
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private LinearLayout card(){return ToolUi.card(this);}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setTypeface(Typeface.DEFAULT,bold?Typeface.BOLD:Typeface.NORMAL);return t;}
    private Button button(String s){Button b=new Button(this);b.setText(s);ToolUi.styleButton(b,false);return b;}
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private void add(LinearLayout parent,View child,int margin){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(margin);parent.addView(child,lp);}
}
