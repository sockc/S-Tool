package com.sockc.unicomhook;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.graphics.Typeface;
import android.text.TextWatcher;
import android.text.Editable;
import android.view.View;
import android.widget.*;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

/** Manual stop and opt-in lock-screen policy. */
public final class FreezeActivity extends ToolActivity {
    private static final ExecutorService WORK=Executors.newSingleThreadExecutor();
    private LinearLayout body,rows;
    private EditText search;
    private TextView status,lockStatus;
    private Button lockToggle,quickButton,quickBatchButton,modeButton;
    private static long[] diagnosticBaseline;
    private static long diagnosticAt;
    private TextView quickStatus;
    private volatile long quickGeneration;
    private long startGeneration;
    private LockFreezeStore lockStore;
    private ExitFreezeStore exitStore;
    private FreezeRunStore runStore;
    private boolean configuredOnly;
    private Button batchButton,filterButton;
    private final Map<String,android.graphics.drawable.Drawable> iconCache=new HashMap<>();
    private List<RootFreeze.Target> apps=Collections.emptyList();
    private final Map<String,FreezePolicy.State> observed=new HashMap<>();
    private boolean busy;
    private volatile boolean resumed;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);ToolUi.window(this);lockStore=new LockFreezeStore(this);exitStore=new ExitFreezeStore(this);runStore=new FreezeRunStore(this);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(ToolUi.color(this,ToolUi.BG));
        body=ToolUi.column(this);body.setPadding(dp(16),dp(12),dp(16),dp(16));scroll.addView(body);setContentView(scroll);
        LinearLayout header=new LinearLayout(this);header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView back=label("‹",26,ToolUi.ACCENT,true);back.setMinHeight(dp(44));back.setMinWidth(dp(44));back.setGravity(android.view.Gravity.CENTER_VERTICAL);back.setContentDescription("返回");back.setFocusable(true);back.setOnClickListener(v->finish());header.addView(back);
        TextView title=label("应用冻结",22,ToolUi.TEXT,true);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView more=label("设置",14,ToolUi.ACCENT,true);more.setMinHeight(dp(44));more.setMinWidth(dp(48));more.setGravity(android.view.Gravity.CENTER);more.setFocusable(true);more.setOnClickListener(v->advanced());header.addView(more);add(header,0);
        LinearLayout controls=ToolUi.group(this);
        lockStatus=label("",13,ToolUi.TEXT,false);lockStatus.setMaxLines(3);controls.addView(lockStatus);
        LinearLayout modes=new LinearLayout(this);
        modeButton=new Button(this);lockToggle=new Button(this);ToolUi.styleButton(modeButton,false);ToolUi.styleButton(lockToggle,false);
        modeButton.setOnClickListener(v->chooseModes());lockToggle.setOnClickListener(v->toggleService());
        ToolUi.addPair(modes,modeButton,lockToggle);controls.addView(modes);
        LinearLayout quickActions=new LinearLayout(this);
        quickButton=new Button(this);quickButton.setText("一键冻结");ToolUi.styleButton(quickButton,false);
        quickBatchButton=new Button(this);quickBatchButton.setText("批量冻结");ToolUi.styleButton(quickBatchButton,false);
        ToolUi.addPair(quickActions,quickButton,quickBatchButton);controls.addView(quickActions);
        quickButton.setOnClickListener(v->quickAll());quickBatchButton.setOnClickListener(v->quickBatch());
        quickStatus=label("仅处理所选应用 · 不开启自动服务",12,ToolUi.MUTED,false);quickStatus.setMaxLines(2);controls.addView(quickStatus);
        add(controls,4);
        search=new EditText(this);search.setSingleLine(true);search.setHint("搜索应用名称或包名");ToolUi.styleInput(search);add(search,10);
        LinearLayout filters=new LinearLayout(this);
        filterButton=new Button(this);batchButton=new Button(this);ToolUi.styleButton(filterButton,false);ToolUi.styleButton(batchButton,false);
        ToolUi.addPair(filters,filterButton,batchButton);add(filters,4);
        filterButton.setOnClickListener(v->{configuredOnly=!configuredOnly;render();});
        batchButton.setOnClickListener(v->batch());
        status=label("正在读取应用…",12,ToolUi.MUTED,false);add(status,4);
        rows=ToolUi.group(this);add(rows,6);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){render();}
            public void afterTextChanged(Editable e){}
        });
        load();
    }
    @Override protected void onResume(){super.onResume();resumed=true;if(lockStatus!=null){refreshLock();refreshExitService();}}
    @Override protected void onPause(){resumed=false;quickGeneration++;super.onPause();}
    private int dp(int n){return ToolUi.dp(this,n);}
    private TextView label(String t,int size,int token,boolean bold){return ToolUi.text(this,t,size,token,bold?Typeface.BOLD:Typeface.NORMAL);}
    private void add(View v,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);body.addView(v,p);}
    private boolean alive(){return !isFinishing()&&!isDestroyed();}
    private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
    private void refreshLock(){
        int mask=runStore.modes();
        modeButton.setText(FreezeModePolicy.label(mask));
        lockStatus.setText((LockFreezeService.running?"自动冻结运行中":runStore.requested()?"服务未运行 · 可恢复":"自动冻结已停止")
                +" · 锁屏"+lockStore.rules().size()+" / 退出"+exitStore.rules().size()+" 项\n"
                +(LockFreezeService.running?LockFreezeService.status:"上次："+runStore.last()));
        lockToggle.setText(LockFreezeService.running?"停止自动冻结":runStore.requested()?"恢复自动冻结":"开启自动冻结");
        lockToggle.setEnabled(LockFreezeService.running||!busy);
        modeButton.setEnabled(!busy);
        quickButton.setEnabled(!busy);quickBatchButton.setEnabled(!busy&&!apps.isEmpty());
    }
    private void advanced(){
        if(!resumed)return;
        String[] items={"运行与耗电诊断","检查 Root","锁屏延迟 "+lockStore.delay()+" 秒","开机恢复 / 严格复查","使用情况访问授权","划卡事件诊断","关联唤醒保护（试验）","取消自动恢复","使用说明"};
        new AlertDialog.Builder(this).setTitle("冻结设置").setItems(items,(d,w)->{
            switch(w){
                case 0:diagnostics();break;
                case 1:checkRoot();break;
                case 2:if(!busy)chooseDelay();break;
                case 3:if(!busy)advancedSwitches();break;
                case 4:if(!busy)openUsageSettings();break;
                case 5:probeSwipe();break;
                case 6:providerPilot();break;
                case 7:cancelRestore();break;
                case 8:new AlertDialog.Builder(this).setTitle("使用说明")
                    .setMessage("只处理明确选择的应用；不解除 Thanox 挂起。强行停止可能中断通知、同步、下载、收款提醒。划卡及关联唤醒保护为试验功能。乖巧模式在应用独立菜单，修改 AppOps 前保存原值，卸载或清除 S-Tool 数据前请恢复。停止自动冻结不会关闭已启用的独立 Provider 防唤醒或恢复乖巧设置。")
                    .setPositiveButton("关闭",null).show();break;
            }
        }).setNegativeButton("关闭",null).show();
    }
    private void advancedSwitches(){
        LinearLayout fields=ToolUi.column(this);fields.setPadding(dp(16),dp(8),dp(16),dp(8));
        CheckBox boot=new CheckBox(this);boot.setText("开机恢复已开启的冻结服务");
        boot.setTextColor(ToolUi.color(this,ToolUi.TEXT));boot.setChecked(runStore.boot());fields.addView(boot);
        boot.setOnCheckedChangeListener((button,on)->{
            if(on){new AlertDialog.Builder(this).setTitle("开启开机恢复？")
                    .setMessage("仅在上次服务处于启用状态时，于开机解锁后恢复通知及监听。手动停止或 Root 失败后不会自动恢复。系统可能限制开机启动；请在 Root 管理器授权。")
                    .setNegativeButton("取消",(d,w)->boot.setChecked(false)).setOnCancelListener(d->boot.setChecked(false))
                    .setPositiveButton("开启",(d,w)->{if(!runStore.boot(true)){toast("保存失败");boot.setChecked(false);}}).show();}
            else if(!runStore.boot(false))toast("保存失败，请重新进入设置");
        });
        CheckBox recheck=new CheckBox(this);recheck.setText("严格冻结后复查一次（120 秒）");
        recheck.setTextColor(ToolUi.color(this,ToolUi.TEXT));recheck.setChecked(lockStore.recheck());fields.addView(recheck);
        recheck.setOnCheckedChangeListener((button,on)->{
            if(on){
                new AlertDialog.Builder(this).setTitle("开启锁屏再次冻结保护？")
                        .setMessage("仅复查本轮严格模式已确认停止的应用，至少120秒后执行一次。亮屏取消；不在亮屏时拦截启动。再次冻结可能中断后台任务和通知。")
                        .setNegativeButton("取消",(d,w)->recheck.setChecked(false))
                        .setOnCancelListener(d->recheck.setChecked(false))
                        .setPositiveButton("开启",(d,w)->{if(!lockStore.recheck(true)){toast("保存失败");recheck.setChecked(false);}}).show();
            }else if(!lockStore.recheck(false)){toast("保存失败，请重新进入设置");}
        });
        new AlertDialog.Builder(this).setTitle("开机恢复 / 严格复查").setView(fields).setPositiveButton("关闭",null).show();
    }
    private void diagnostics(){
        long[] now=FreezeRuntimeStats.snapshot();
        long elapsed=android.os.SystemClock.elapsedRealtime();
        String report="运行模式："+FreezeModePolicy.label(runStore.modes())+"\n服务："+(LockFreezeService.running?"运行中":"未运行")
                +"\n"+FreezeRootStatus.describe()+"\n当前状态："+LockFreezeService.status+"\n上次："+LockFreezeService.lastResult
                +"\n退出检测："+ExitFreezeMonitor.status+"\n使用情况权限："+(ExitFreezeMonitor.permitted(this)?"已授权":"未授权")
                +"\n通知权限："+(FreezeRunStore.notifications(this)?"可用":"未开启")+"\n\n"
                +(diagnosticBaseline==null?"本进程累计（重启清零）":"自标记起 "+Math.max(0,(elapsed-diagnosticAt)/1000)+" 秒的增量")
                +"\n"+diagnosticCounters(now)+"\n\n仅统计实际执行次数及时间，不是电池耗电量；不含来源应用进程的 Hook 开销。";
        TextView detail=label(report,13,ToolUi.TEXT,false);detail.setTextIsSelectable(true);detail.setPadding(dp(16),dp(8),dp(16),dp(8));
        ScrollView scroll=new ScrollView(this);scroll.addView(detail);
        new AlertDialog.Builder(this).setTitle("运行与耗电诊断").setView(scroll)
                .setNegativeButton("关闭",null).setNeutralButton("标记基线",(d,w)->{
                    diagnosticBaseline=FreezeRuntimeStats.snapshot();diagnosticAt=android.os.SystemClock.elapsedRealtime();toast("已标记基线，下次查看显示增量");
                }).setPositiveButton("复制",(d,w)->{
                    android.content.ClipboardManager cm=getSystemService(android.content.ClipboardManager.class);
                    if(cm!=null){cm.setPrimaryClip(android.content.ClipData.newPlainText("冻结运行诊断",report));toast("已复制");}
                }).show();
    }
    private long count(long[] now,FreezeRuntimeStats.Event e){
        return diagnosticBaseline==null?FreezeRuntimeStats.get(now,e):FreezeRuntimeStats.delta(diagnosticBaseline,now,e);
    }
    private String diagnosticCounters(long[] now){
        return "Root 命令 "+count(now,FreezeRuntimeStats.Event.ROOT_ATTEMPT)+" 次 · 失败 "+count(now,FreezeRuntimeStats.Event.ROOT_FAILURE)
                +" 次 · 耗时 "+count(now,FreezeRuntimeStats.Event.ROOT_MS)+" ms\n"
                +"退出轮询 "+count(now,FreezeRuntimeStats.Event.EXIT_POLL)+" 次\n"
                +"划卡重开核验 "+count(now,FreezeRuntimeStats.Event.SWIPE_REOPEN_QUERY)+" 次\n"
                +"锁屏闹钟设置 "+count(now,FreezeRuntimeStats.Event.LOCK_ALARM_SET)+" 次\n"
                +"锁屏 WakeLock "+count(now,FreezeRuntimeStats.Event.LOCK_WAKE_ACQUIRE)+" 次 · 估计持有 "+count(now,FreezeRuntimeStats.Event.LOCK_WAKE_MS)+" ms\n"
                +"划卡入队 "+count(now,FreezeRuntimeStats.Event.SWIPE_QUEUED)+" · 已核验停止 "+count(now,FreezeRuntimeStats.Event.SWIPE_VERIFIED)
                +" · 跳过 "+count(now,FreezeRuntimeStats.Event.SWIPE_SKIPPED)+" · 失败 "+count(now,FreezeRuntimeStats.Event.SWIPE_FAILED);
    }
    private void chooseModes(){
        if(busy||!resumed)return;
        String[] labels={"仅手动（不运行自动服务）","轻量 · 仅划卡（试验）","轻量 · 仅锁屏","轻量 · 划卡及锁屏（试验）","自定义触发方式"};
        new AlertDialog.Builder(this).setTitle("运行模式 · 保留应用名单")
                .setItems(labels,(d,w)->{
                    if(w==0)applyModes(FreezeModePolicy.MANUAL);
                    else if(w==1)applyModes(FreezeModePolicy.SWIPE);
                    else if(w==2)applyModes(FreezeModePolicy.LOCK);
                    else if(w==3)applyModes(FreezeModePolicy.LOCK|FreezeModePolicy.SWIPE);
                    else chooseCustomModes();
                }).setNegativeButton("取消",null).show();
    }
    private void chooseCustomModes(){
        int[] flags={FreezeModePolicy.LOCK,FreezeModePolicy.EXIT,FreezeModePolicy.SWIPE};
        String[] names={"锁屏延迟冻结","退出前台延迟冻结（亮屏每10秒查询）","划卡自动冻结（试验）"};
        boolean[] on=new boolean[flags.length];
        for(int i=0;i<flags.length;i++)on[i]=runStore.mode(flags[i]);
        new AlertDialog.Builder(this).setTitle("独立触发开关")
                .setMultiChoiceItems(names,on,(d,w,checked)->on[w]=checked)
                .setNegativeButton("取消",null).setPositiveButton("保存",(d,w)->{
                    int mask=0;for(int i=0;i<flags.length;i++)if(on[i])mask|=flags[i];applyModes(mask);
                }).show();
    }
    private void applyModes(int mask){
        if(busy||!resumed||!FreezeModePolicy.valid(mask))return;
        if(FreezeModePolicy.has(mask,FreezeModePolicy.SWIPE)){
            new AlertDialog.Builder(this).setTitle("启用划卡试验策略？")
                    .setMessage("需在 LSPosed 手动勾选当前系统桌面并重启桌面，授权使用情况访问及开启自动服务。仅处理已配置名单；全部清除暂仅诊断。仅划卡时不启动周期检测或锁屏闹钟。厂商兼容性尚未实测。")
                    .setNegativeButton("取消",null).setPositiveButton("确认",(d,w)->saveModes(mask)).show();
        }else saveModes(mask);
    }
    private void saveModes(int mask){
        if(!runStore.modes(mask)){toast("模式保存失败");return;}
        refreshExitService();refreshLock();
        if(mask==FreezeModePolicy.MANUAL){
            toast("已关闭全部自动触发，保留应用名单");return;
        }
        if((FreezeModePolicy.has(mask,FreezeModePolicy.SWIPE)||FreezeModePolicy.has(mask,FreezeModePolicy.EXIT))
                &&!ExitFreezeMonitor.permitted(this))openUsageSettings();
        else toast("运行模式已保存；服务未启用时需手动开启");
    }
    private void cancelRestore(){
        if(!resumed)return;
        startGeneration++;
        if(!runStore.stopped("已手动取消自动恢复")){toast("保存失败");return;}
        if(LockFreezeService.running)try{
            startService(new Intent(this,LockFreezeService.class).setAction(LockFreezeService.STOP));
        }catch(Exception e){stopService(new Intent(this,LockFreezeService.class));}
        refreshLock();lockToggle.postDelayed(()->{if(alive())refreshLock();},400);
    }
    private void providerPilot(){
        if(busy||!resumed)return;
        String[] sources={ProviderWakePilotPolicy.SPOTIFY,ProviderWakePilotPolicy.EDGE,ProviderWakePilotPolicy.META};
        String[] names={"Spotify → Facebook","Microsoft Edge → Facebook","Meta App Manager → Facebook"};
        boolean[] selected=new boolean[sources.length];
        for(int i=0;i<sources.length;i++)selected[i]=ProviderWakePilotStore.enabled(this,sources[i]);
        new AlertDialog.Builder(this).setTitle("关联唤醒保护（试验）")
                .setMessage("仅拦截已停止 Facebook 的指定 Provider 获取请求。需在 LSPosed 手动勾选对应来源应用并重启来源应用。关闭后新的匹配请求直接放行。不修改系统框架；可能影响来源应用的 Facebook 登录或分享。")
                .setPositiveButton("设置",(d,w)->new AlertDialog.Builder(this)
                        .setTitle("选择关联唤醒来源")
                        .setMultiChoiceItems(names,selected,(dialog,which,on)->selected[which]=on)
                        .setNegativeButton("取消",null)
                        .setPositiveButton("保存",(dialog,which)->{
                            boolean ok=true;
                            for(int i=0;i<sources.length;i++)ok=ProviderWakePilotStore.set(this,sources[i],selected[i])&&ok;
                            toast(ok?"已保存；启用需要重启来源应用":"部分设置保存失败，请重新检查");
                        }).show())
                .setNegativeButton("关闭",null).show();
    }
    private void probeSwipe(){
        if(busy||!resumed)return;
        new AlertDialog.Builder(this).setTitle("读取最近任务移除事件？")
                .setMessage("先打开普通测试应用，在最近任务中划掉，再返回此处读取。此操作申请 Root 读取有限的系统事件，可能包含应用组件名；不保存、不上传、不停止应用。")
                .setNegativeButton("取消",null).setPositiveButton("读取",(d,w)->{
                    busy=true;render();
                    WORK.execute(()->{
                        String result;
                        try{result=SwipeProbe.describe(SwipeProbe.read());}
                        catch(Exception e){result="诊断失败："+FreezeRootStatus.describe();}
                        final String report=result;
                        runOnUiThread(()->{
                            if(!alive())return;busy=false;render();if(!resumed)return;
                            TextView detail=label(report,12,ToolUi.TEXT,false);detail.setTextIsSelectable(true);detail.setPadding(dp(16),dp(8),dp(16),dp(8));
                            ScrollView scroll=new ScrollView(this);scroll.addView(detail);
                            new AlertDialog.Builder(this).setTitle("划卡事件诊断").setView(scroll)
                                    .setNegativeButton("关闭",null).setPositiveButton("复制",(a1,b1)->{
                                        android.content.ClipboardManager cm=getSystemService(android.content.ClipboardManager.class);
                                        if(cm!=null){cm.setPrimaryClip(android.content.ClipData.newPlainText("划卡诊断",report));toast("已复制诊断结果");}
                                    }).show();
                        });
                    });
                }).show();
    }
    private void quickAll(){
        if(busy||!resumed)return;
        final List<QuickFreezePolicy.Entry> plan;
        try{plan=QuickFreezePolicy.plan(lockStore.rules(),exitStore.rules());}
        catch(Exception e){toast("冻结名单无效，请检查配置");return;}
        if(plan.isEmpty()){toast("请先配置锁屏或退出冻结名单");return;}
        new AlertDialog.Builder(this).setTitle("一键冻结 "+plan.size()+" 个已配置应用？")
                .setMessage("忽略延迟，沿用各应用的锁屏严格模式设置。跳过活跃应用和受保护应用。可能中断消息、下载和同步；不改变自动冻结服务状态。离开页面取消未执行任务。")
                .setNegativeButton("取消",null).setPositiveButton("立即冻结",(d,w)->{
                    startQuick(guard->QuickFreeze.all(getApplicationContext(),plan,guard));
                }).show();
    }
    private void quickBatch(){
        if(busy||!resumed)return;
        List<RootFreeze.Target> visible=visibleApps();
        if(visible.isEmpty()){toast("没有可冻结应用");return;}
        String[] labels=new String[visible.size()];boolean[] checked=new boolean[visible.size()];
        List<QuickFreezePolicy.Entry> snapshots=new ArrayList<>();
        try{
            for(int i=0;i<visible.size();i++){
                RootFreeze.Target t=visible.get(i);labels[i]=t.label+" · "+t.pkg;
                snapshots.add(QuickFreeze.explicit(t,lockStore.rule(t),exitStore.rule(t)));
            }
        }catch(IllegalArgumentException e){toast("应用身份已变化，请重新打开页面");return;}
        new AlertDialog.Builder(this).setTitle("选择立即冻结的应用（当前筛选）")
                .setMultiChoiceItems(labels,checked,(d,w,on)->checked[w]=on)
                .setNegativeButton("取消",null).setPositiveButton("下一步",(d,w)->{
                    List<QuickFreezePolicy.Entry> selected=new ArrayList<>();
                    for(int i=0;i<checked.length;i++)if(checked[i])selected.add(snapshots.get(i));
                    if(selected.isEmpty()){toast("请选择应用");return;}
                    final List<QuickFreezePolicy.Entry> plan;
                    try{plan=QuickFreezePolicy.explicitPlan(selected);}
                    catch(IllegalArgumentException e){toast("每次最多冻结 "+QuickFreezePolicy.MAX_TARGETS+" 个应用");return;}
                    new AlertDialog.Builder(this).setTitle("立即冻结 "+plan.size()+" 个应用？")
                            .setMessage("仅本次处理所选应用，不改变冻结名单。遵守活动保护及已设严格模式，可能中断通知、下载和同步；离开页面取消未执行任务。")
                            .setNegativeButton("取消",null).setPositiveButton("冻结",(a,x)->startQuick(guard->QuickFreeze.all(getApplicationContext(),plan,guard))).show();
                }).show();
    }
    private void quickSingle(RootFreeze.Target t){
        if(busy||!resumed)return;
        LockFreezePolicy.Rule lock=lockStore.rule(t),exit=exitStore.rule(t);
        new AlertDialog.Builder(this).setTitle("立即冻结 "+t.label+"？")
                .setMessage("仅处理此应用，遵守前台及播放、通话保护。"+(lock!=null&&lock.strict?"按已设严格模式执行，可能中断普通后台服务。":"按普通保护模式执行。")+"不改变冻结名单或自动服务。")
                .setNegativeButton("取消",null).setPositiveButton("冻结",(d,w)->{
                    startQuick(guard->QuickFreeze.single(getApplicationContext(),t,lock,exit,guard));
                }).show();
    }
    private interface QuickAction {QuickFreeze.Result execute(java.util.function.BooleanSupplier guard);}
    private void startQuick(QuickAction action){
        if(busy||!resumed)return;
        long token=++quickGeneration;
        busy=true;quickStatus.setText("正在核验并冻结…");render();
        WORK.execute(()->{
            QuickFreeze.Result result;
            try{result=action.execute(()->resumed&&quickGeneration==token);}
            catch(Exception e){result=new QuickFreeze.Result();result.error="立即冻结任务异常";}
            final QuickFreeze.Result done=result;
            runOnUiThread(()->{
                if(!alive())return;busy=false;observed.putAll(done.observed);
                quickStatus.setText(done.summary()+(done.error==null?"":" · "+done.error));render();
                if(resumed)toast(done.summary()+(done.error==null?"":"\n"+done.error));
            });
        });
    }
    private void checkRoot(){
        if(busy||!resumed)return;
        busy=true;render();
        WORK.execute(()->{
            boolean ok=false;
            try{FreezeRootStatus.run("true",12);ok=true;}catch(Exception ignored){}
            final boolean result=ok;
            runOnUiThread(()->{
                if(!alive())return;
                busy=false;render();
                if(resumed)toast(result?"Root 核验成功":FreezeRootStatus.describe());
            });
        });
    }
    private void chooseDelay(){
        int selected=0;String[] labels=new String[LockFreezePolicy.DELAYS.length];
        for(int i=0;i<labels.length;i++){int n=LockFreezePolicy.DELAYS[i];labels[i]=n+" 秒";if(n==lockStore.delay())selected=i;}
        new AlertDialog.Builder(this).setTitle("锁屏延迟（下次锁屏生效）")
                .setSingleChoiceItems(labels,selected,(d,w)->{
                    if(!lockStore.delay(LockFreezePolicy.DELAYS[w]))toast("保存失败");
                    d.dismiss();refreshLock();
                }).setNegativeButton("取消",null).show();
    }
    private void toggleService(){
        if(!resumed)return;
        if(LockFreezeService.running){startGeneration++;if(!runStore.stopped("已手动停止")){toast("停止设置保存失败");return;}
            try{startService(new Intent(this,LockFreezeService.class).setAction(LockFreezeService.STOP));}
            catch(Exception e){stopService(new Intent(this,LockFreezeService.class));}
            lockToggle.setText("正在停止…");lockToggle.postDelayed(()->{if(alive())refreshLock();},400);return;}
        if(busy)return;
        if(runStore.modes()==FreezeModePolicy.MANUAL){chooseModes();return;}
        if(lockStore.rules().isEmpty()&&exitStore.rules().isEmpty()){toast("先选择至少一个冻结应用");return;}
        if(!runStore.usable()){
            if((runStore.mode(FreezeModePolicy.EXIT)||runStore.mode(FreezeModePolicy.SWIPE))&&!ExitFreezeMonitor.permitted(this))openUsageSettings();
            else toast("当前触发方式没有有效应用名单，请检查配置");return;
        }
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},18205);
            toast("请允许通知，再开启自动冻结");return;
        }
        if(!FreezeRunStore.notifications(this)){toast("请在系统设置开启 S-Tool 智能冻结通知");return;}
        new AlertDialog.Builder(this).setTitle("开启智能冻结？")
                .setMessage("仅对已选择的应用生效。显示可停止的服务通知；可独立开启开机恢复，异常退出后可手动恢复。冻结可能中断通知和后台任务。")
                .setNegativeButton("取消",null).setPositiveButton("开启",(d,w)->{
                    final long generation=++startGeneration,revision=runStore.modeRevision();
                    busy=true;render();
                    WORK.execute(()->{
                        String failure=null;
                        try{FreezeRootStatus.run("true",12);}catch(Exception e){failure=FreezeRootStatus.describe();}
                        final String error=failure;
                        runOnUiThread(()->{
                            if(!alive())return;busy=false;render();
                            if(!resumed||generation!=startGeneration||revision!=runStore.modeRevision())return;
                            if(error!=null){toast(error);return;}
                            if(!runStore.usable()||!FreezeRunStore.notifications(this)){toast("冻结配置或授权已变化，请重新开启");return;}
                            try{startForegroundService(new Intent(this,LockFreezeService.class));lockToggle.postDelayed(()->{if(alive())refreshLock();},500);}
                            catch(Exception e){toast("无法开启锁屏冻结服务");}
                        });
                    });
                }).show();
    }
    private void manage(RootFreeze.Target target){
        if(busy||!resumed)return;
        boolean selected=lockStore.selected(target);
        String[] items=selected?new String[]{"检查 / 手动冻结","取消锁屏冻结","独立锁屏策略","退出前台冻结","冻结记录","乖巧模式（试验）"}:new String[]{"检查 / 手动冻结","加入锁屏冻结","退出前台冻结","冻结记录","乖巧模式（试验）"};
        new AlertDialog.Builder(this).setTitle(target.label)
                .setItems(items,(d,w)->{
                    if(w==items.length-1){gentleMenu(target);return;}
                    if(w==0){run(target,false);return;}
                    if(w==2&&selected){configure(target);return;}
                    if(w==(selected?3:2)){configureExit(target);return;}
                    if(w==(selected?4:3)){new AlertDialog.Builder(this).setTitle(target.label+" · 冻结记录")
                            .setMessage(FreezeHistory.describe(this,target)).setPositiveButton("关闭",null).show();return;}
                    if(selected){if(!lockStore.set(this,target,false))toast("保存失败");render();return;}
                    new AlertDialog.Builder(this).setTitle("加入锁屏冻结？")
                            .setMessage("锁屏延迟后可自动强行停止 "+target.label+"。可能中断消息、付款/收款提醒、同步或下载。仅此应用生效。")
                            .setNegativeButton("取消",null).setPositiveButton("加入",(a,b)->{
                                if(!lockStore.set(this,target,true))toast("应用身份已变化、保存失败或已达到 20 个上限");
                                render();
                            }).show();
                }).setNegativeButton("取消",null).show();
    }
    private void gentleMenu(RootFreeze.Target target){
        if(busy||!resumed)return;
        new AlertDialog.Builder(this).setTitle(target.label+" · 乖巧模式（试验）")
                .setItems(new String[]{"检查原生后台限制","启用 / 手动重新应用","恢复原设置"},(d,w)->{
                    if(w==0){runGentle(target,0);return;}
                    new AlertDialog.Builder(this).setTitle(w==1?"启用乖巧后台限制？":"恢复原后台设置？")
                            .setMessage(w==1?"仅修改此应用的 RUN_ANY_IN_BACKGROUND AppOp。先保存原值，不强行停止、不挂起、不周期重写；可能影响通知、后台同步和下载。厂商可能覆盖此设置。":"仅恢复 S-Tool 保存的原值，不重置其他权限。外部设置发生变化时不强制覆盖。")
                            .setNegativeButton("取消",null).setPositiveButton("确认",(a,b)->runGentle(target,w)).show();
                }).setNegativeButton("关闭",null).show();
    }
    private void runGentle(RootFreeze.Target target,int action){
        if(busy||!resumed)return;
        busy=true;render();
        WORK.execute(()->{
            String message;
            try{
                android.content.Context c=getApplicationContext();
                message=action==0?GentleStore.inspect(c,target):action==1?GentleStore.apply(c,target):GentleStore.restore(c,target);
            }catch(RootCommandRunner.Failure e){message=FreezeRootStatus.describe()+"；如已有原值备份，请检查后恢复";}
            catch(Exception e){message=e.getMessage()==null?"乖巧模式操作失败":e.getMessage();}
            final String result=message;
            runOnUiThread(()->{
                if(!alive())return;busy=false;render();
                if(resumed)new AlertDialog.Builder(this).setTitle(target.label+" · 乖巧模式").setMessage(result)
                        .setPositiveButton("关闭",null).show();
            });
        });
    }
    private void configure(RootFreeze.Target target){
        LockFreezePolicy.Rule rule=lockStore.rule(target);if(rule==null)return;
        LinearLayout fields=ToolUi.column(this);fields.setPadding(dp(20),dp(8),dp(20),dp(4));
        fields.addView(label("独立锁屏延迟",14,ToolUi.TEXT,true));
        Spinner spinner=new Spinner(this);List<String> labels=new ArrayList<>();
        labels.add("跟随全局（"+lockStore.delay()+" 秒）");
        for(int seconds:LockFreezePolicy.DELAYS)labels.add(seconds+" 秒");
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);spinner.setAdapter(adapter);
        for(int i=0;i<LockFreezePolicy.DELAYS.length;i++)if(rule.delay==LockFreezePolicy.DELAYS[i])spinner.setSelection(i+1);
        fields.addView(spinner);
        CheckBox strict=new CheckBox(this);strict.setText("严格冻结（包括普通后台服务）");strict.setChecked(rule.strict);
        strict.setTextColor(ToolUi.color(this,ToolUi.TEXT));fields.addView(strict);
        fields.addView(label("严格模式可能中断后台下载、同步和通知。仍跳过前台服务、播放及通话。下次锁屏生效。",12,ToolUi.MUTED,false));
        new AlertDialog.Builder(this).setTitle(target.label+" · 冻结策略").setView(fields)
                .setNegativeButton("取消",null).setPositiveButton("保存",(d,w)->{
                    int index=spinner.getSelectedItemPosition();int delay=index<=0?0:LockFreezePolicy.DELAYS[index-1];
                    if(!lockStore.configure(this,target,delay,strict.isChecked()))toast("保存失败，应用身份或选择已变化");
                    render();
                }).show();
    }
    private void openUsageSettings(){
        if(Build.VERSION.SDK_INT<29){toast("退出冻结需要 Android 10 或更高版本");return;}
        if(ExitFreezeMonitor.permitted(this)){toast("使用情况访问已授权");return;}
        new AlertDialog.Builder(this).setTitle("授权使用情况访问")
                .setMessage("用于退出冻结的前台事件检测及划卡时一次性核验是否重新打开应用。仅在亮屏期间读取，不保存使用轨迹、不上传数据。可在系统设置随时撤销。")
                .setNegativeButton("取消",null).setPositiveButton("打开设置",(d,w)->{
                    try{startActivity(new Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS));}
                    catch(Exception e){toast("请在系统设置中手动授权 S-Tool 使用情况访问");}
                }).show();
    }
    private void refreshExitService(){
        if(LockFreezeService.running)try{
            startService(new Intent(this,LockFreezeService.class).setAction(LockFreezeService.REFRESH_EXIT));
        }catch(Exception ignored){}
    }
    private void configureExit(RootFreeze.Target target){
        if(Build.VERSION.SDK_INT<29){toast("退出冻结需要 Android 10 或更高版本");return;}
        LockFreezePolicy.Rule old=exitStore.rule(target);
        String[] labels=new String[LockFreezePolicy.DELAYS.length+1];labels[0]="关闭";
        int checked=0;
        for(int i=0;i<LockFreezePolicy.DELAYS.length;i++){
            int seconds=LockFreezePolicy.DELAYS[i];labels[i+1]=seconds+" 秒";
            if(old!=null&&old.delay==seconds)checked=i+1;
        }
        new AlertDialog.Builder(this).setTitle(target.label+" · 退出前台冻结")
                .setSingleChoiceItems(labels,checked,(d,w)->{
                    d.dismiss();int seconds=w==0?0:LockFreezePolicy.DELAYS[w-1];
                    if(seconds==0){if(!exitStore.set(this,target,0))toast("保存失败");refreshExitService();render();return;}
                    new AlertDialog.Builder(this).setTitle("确认退出冻结？")
                            .setMessage("应用界面不可见后至少等待 "+seconds+" 秒，再核验是否可以停止。重新打开取消；锁屏转交独立锁屏策略。可能中断后台消息和任务。")
                            .setNegativeButton("取消",null).setPositiveButton("开启",(a,b)->{
                                if(!exitStore.set(this,target,seconds)){toast("应用身份已变化、保存失败或已达到 20 个上限");return;}
                                refreshExitService();render();
                                if(!ExitFreezeMonitor.permitted(this))openUsageSettings();
                            }).show();
                }).setNegativeButton("取消",null).show();
    }
    private String ruleLabel(RootFreeze.Target t){
        LockFreezePolicy.Rule rule=lockStore.rule(t),exit=exitStore.rule(t);
        return (rule==null?"":("锁屏 "+rule.seconds(lockStore.delay())+" 秒"+(rule.strict?" · 严格":"")+" · "))
                +(exit==null?"":"退出 "+exit.delay+" 秒 · ");
    }
    private void load(){
        busy=true;
        WORK.execute(()->{
            List<RootFreeze.Target> list;String failure=null;
            try{list=RootFreeze.candidates(getApplicationContext());}
            catch(Exception e){list=Collections.emptyList();failure="读取应用失败";}
            final List<RootFreeze.Target> result=list;final String error=failure;
            runOnUiThread(()->{if(!alive())return;busy=false;apps=result;render();if(error!=null)toast(error);});
        });
    }
    private static String describe(FreezePolicy.State state){
        if(state==null)return "未核验 · 点击检查";
        switch(state){
            case STOPPED:return "上次核验：已停止（未挂起）";
            case NOT_STOPPED:return "上次核验：未停止";
            case SUSPENDED:return "上次核验：系统已挂起";
            case UNAVAILABLE:return "上次核验：应用不可用";
            default:return "上次核验：状态未知";
        }
    }
    private boolean configured(RootFreeze.Target app){return lockStore.selected(app)||exitStore.rule(app)!=null||GentleStore.recorded(this,app);}
    private List<RootFreeze.Target> visibleApps(){
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<RootFreeze.Target> first=new ArrayList<>(),rest=new ArrayList<>();
        for(RootFreeze.Target app:apps){
            if(!app.label.toLowerCase(Locale.ROOT).contains(q)&&!app.pkg.toLowerCase(Locale.ROOT).contains(q))continue;
            if(configured(app))first.add(app);else if(!configuredOnly)rest.add(app);
        }
        first.addAll(rest);return first;
    }
    private void batch(){
        if(busy||!resumed)return;
        List<RootFreeze.Target> visible=visibleApps();
        if(visible.isEmpty()){toast("没有可配置应用");return;}
        String[] names=new String[visible.size()];boolean[] checked=new boolean[visible.size()],original=new boolean[visible.size()];
        for(int i=0;i<visible.size();i++){RootFreeze.Target t=visible.get(i);names[i]=t.label+" · "+t.pkg;original[i]=checked[i]=lockStore.selected(t);}
        new AlertDialog.Builder(this).setTitle("批量设置锁屏冻结（当前筛选）")
                .setMultiChoiceItems(names,checked,(d,w,on)->checked[w]=on)
                .setNegativeButton("取消",null).setPositiveButton("保存",(d,w)->{
                    Map<RootFreeze.Target,Boolean> changes=new LinkedHashMap<>();
                    for(int i=0;i<visible.size();i++)if(checked[i]!=original[i])changes.put(visible.get(i),checked[i]);
                    if(changes.isEmpty())return;
                    new AlertDialog.Builder(this).setTitle("确认批量修改 "+changes.size()+" 项？")
                            .setMessage("只修改勾选变化的锁屏名单，保留其余应用的独立延迟及严格模式。新增项为普通模式；不会立即停止应用。")
                            .setNegativeButton("取消",null).setPositiveButton("确认",(a,b)->{
                                busy=true;render();
                                WORK.execute(()->{
                                    boolean ok=false;try{ok=lockStore.batch(getApplicationContext(),changes);}catch(Exception ignored){}
                                    final boolean saved=ok;runOnUiThread(()->{
                                        if(!alive())return;busy=false;render();
                                        toast(saved?"批量配置已保存":"保存失败：应用身份变化、超出20项上限或存储异常");
                                    });
                                });
                            }).show();
                }).show();
    }
    private View compactRow(RootFreeze.Target app){
        LinearLayout row=new LinearLayout(this);row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(48));row.setPadding(dp(4),dp(2),dp(4),dp(2));
        ImageView icon=new ImageView(this);
        android.graphics.drawable.Drawable image=iconCache.get(app.pkg);
        if(image==null)try{image=getPackageManager().getApplicationIcon(app.pkg);iconCache.put(app.pkg,image);}catch(Exception ignored){}
        icon.setImageDrawable(image);icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(icon,new LinearLayout.LayoutParams(dp(32),dp(32)));
        LinearLayout copy=ToolUi.column(this);
        TextView name=label(app.label,15,ToolUi.TEXT,true);name.setSingleLine(true);name.setEllipsize(android.text.TextUtils.TruncateAt.END);copy.addView(name);
        String rule=ruleLabel(app);
        String detail=rule.isEmpty()?app.pkg:rule.substring(0,rule.length()-3);
        FreezePolicy.State state=observed.get(app.pkg);
        if(GentleStore.recorded(this,app))detail+=" · 乖巧原值已备份";
        if(state!=null)detail+=" · "+describe(state);
        TextView sub=label(detail,12,ToolUi.MUTED,false);sub.setMaxLines(2);sub.setEllipsize(android.text.TextUtils.TruncateAt.END);copy.addView(sub);
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);cp.setMarginStart(dp(10));row.addView(copy,cp);
        TextView freeze=label("冻结",13,ToolUi.ACCENT,true);
        freeze.setGravity(android.view.Gravity.CENTER);freeze.setMinWidth(dp(48));freeze.setMinHeight(dp(44));freeze.setFocusable(true);freeze.setEnabled(!busy);
        freeze.setContentDescription("立即冻结 "+app.label);freeze.setOnClickListener(v->quickSingle(app));row.addView(freeze);
        row.addView(label("›",16,ToolUi.MUTED,false));
        row.setFocusable(true);row.setOnClickListener(v->manage(app));return row;
    }
    private void render(){
        rows.removeAllViews();List<RootFreeze.Target> visible=visibleApps();
        filterButton.setText(configuredOnly?"仅已配置":"全部应用");
        batchButton.setText("批量锁屏配置");batchButton.setEnabled(!busy&&!visible.isEmpty());
        for(RootFreeze.Target app:visible)ToolUi.addEntry(rows,compactRow(app));
        status.setText((busy?"操作中… · ":"")+"可管理 "+apps.size()+" 个 · 显示 "+visible.size()+" 个");
        if(visible.isEmpty())rows.addView(label("没有匹配应用",13,ToolUi.MUTED,false));refreshLock();
    }
    private void run(RootFreeze.Target target,boolean stop){
        if(busy||!resumed)return;
        busy=true;render();
        WORK.execute(()->{
            FreezePolicy.State state=FreezePolicy.State.UNKNOWN;String error=null;
            try{state=stop?RootFreeze.stop(getApplicationContext(),target):RootFreeze.inspect(getApplicationContext(),target);}
            catch(RootCommandRunner.Failure e){error=FreezeRootStatus.describe();}
            catch(Exception e){error=e.getMessage()==null?"Root 操作失败":e.getMessage();}
            final FreezePolicy.State result=state;final String failure=error;
            runOnUiThread(()->{
                if(!alive())return;busy=false;observed.put(target.pkg,result);render();
                if(!resumed)return;
                if(failure!=null){toast(failure);return;}
                if(stop){toast(result==FreezePolicy.State.STOPPED?"已核验强行停止，未挂起应用":"停止状态未确认，请重新检查");return;}
                AlertDialog.Builder d=new AlertDialog.Builder(this).setTitle(target.label)
                        .setMessage(describe(result)+"\n\n"+target.pkg+"\n\n强行停止会结束后台任务及通知，不会灰化原始图标。")
                        .setNegativeButton("关闭",null);
                if(FreezePolicy.canStop(result))d.setPositiveButton("确认冻结",(dialog,which)->run(target,true));
                if(result==FreezePolicy.State.SUSPENDED)d.setMessage("当前由系统或其他工具挂起。请在原管理工具中解冻后再使用本功能。S-Tool 不会自动解除挂起。");
                d.show();
            });
        });
    }
}
