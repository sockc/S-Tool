package com.sockc.unicomhook;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.pm.ApplicationInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class NetworkFirewallActivity extends ToolActivity {
    private int BG,TEXT,BLUE,GRAY,RED,GREEN;
    private static final ExecutorService WORK=Executors.newSingleThreadExecutor();
    private static final class App {
        final String pkg,label; final int uid; final boolean eligible;
        App(String p,String l,int u,boolean e){pkg=p;label=l;uid=u;eligible=e;}
    }
    private final List<App> apps=new ArrayList<>();
    private FirewallUiPolicy.ViewState state=new FirewallUiPolicy.ViewState(null,null);
    private LinearLayout list;
    private TextView status,rootState,v4State,v6State,counts;
    private EditText search;
    private Button refresh,clear,diagnostic;
    private final List<Button> filters=new ArrayList<>();
    private boolean busy;
    private int limit=40,filter=0;
    private String report="尚未检查";

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        BG=ToolUi.color(this,ToolUi.BG);TEXT=ToolUi.color(this,ToolUi.TEXT);BLUE=ToolUi.color(this,ToolUi.ACCENT);
        GRAY=ToolUi.color(this,ToolUi.MUTED);RED=ToolUi.color(this,ToolUi.DANGER);GREEN=ToolUi.color(this,ToolUi.SUCCESS);
        ToolUi.window(this);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        LinearLayout root=column();root.setBackgroundColor(BG);root.setPadding(dp(ToolUi.PAGE_PADDING),dp(12),dp(ToolUi.PAGE_PADDING),dp(18));scroll.addView(root);
        TextView back=text("‹ 返回",15,BLUE,true);back.setPadding(dp(4),dp(8),dp(4),dp(8));back.setMinHeight(dp(48));back.setGravity(Gravity.CENTER_VERTICAL);back.setFocusable(true);back.setBackground(ToolUi.ripple(this,Color.TRANSPARENT,10));back.setOnClickListener(v->finish());root.addView(back);
        root.addView(text("应用断网",26,TEXT,true));
        add(root,text("Root 防火墙 · Wi-Fi / 移动数据 · IPv4 / IPv6",12,GRAY,false),4);
        LinearLayout card=card();status=text("尚未检查",13,TEXT,true);card.addView(status);
        rootState=statusRow(card,"Root 权限");v4State=statusRow(card,"IPv4 防火墙");v6State=statusRow(card,"IPv6 防火墙");
        counts=text("已断网 — · 异常 — · 可管理 —",12,TEXT,true);add(card,counts,8);
        LinearLayout controls=row();refresh=button("刷新");refresh.setOnClickListener(v->refresh());
        diagnostic=button("诊断");diagnostic.setOnClickListener(v->showDiagnostic());
        clear=button("全部恢复");ToolUi.styleButton(clear,true);clear.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("解除全部 S-Tool 断网").setMessage("仅移除本工具创建的 IPv4 / IPv6 规则，其他防火墙规则不变。").setNegativeButton("取消",null).setPositiveButton("解除",(dialog,w)->run("正在恢复联网…",()->RootNetworkFirewall.clear(getApplicationContext()),false)).show());
        for(Button b:Arrays.asList(refresh,diagnostic,clear))controls.addView(b,new LinearLayout.LayoutParams(0,-2,1));
        add(card,controls,4);add(card,text("仅管理本工具规则；不接管 VPN。重启后需重新核验。",11,GRAY,false),2);add(root,card,10);
        search=new EditText(this);search.setSingleLine(true);search.setHint("搜索应用名称或包名");ToolUi.styleInput(search);add(root,search,8);
        LinearLayout filterRow=row();filterRow.setBackground(ToolUi.surface(this));filterRow.setPadding(dp(3),dp(3),dp(3),dp(3));String[] labels={"全部","已断网","异常","其他"};
        for(int i=0;i<labels.length;i++){final int index=i;Button b=button(labels[i]);filters.add(b);b.setOnClickListener(v->{filter=index;limit=40;render();});filterRow.addView(b,new LinearLayout.LayoutParams(0,-2,1));}
        add(root,filterRow,4);list=column();add(root,list,2);
        root.setFocusableInTouchMode(true);setContentView(scroll);root.requestFocus();
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){limit=40;render();}public void afterTextChanged(Editable e){}});
        String initial=getIntent().getStringExtra("initial_package");if(initial!=null)search.setText(initial);refresh();
    }
    private TextView statusRow(LinearLayout parent,String label){
        LinearLayout r=row();TextView name=text(label,12,GRAY,false);r.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        TextView value=text("未知",12,GRAY,true);r.addView(value);add(parent,r,4);return value;
    }
    private List<App> loadApps(){
        List<App> result=new ArrayList<>();
        for(ApplicationInfo a:getPackageManager().getInstalledApplications(0)){
            if(a.packageName.equals(getPackageName())||(a.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0)continue;
            String label=String.valueOf(a.loadLabel(getPackageManager()));
            result.add(new App(a.packageName,label,a.uid,RootNetworkFirewall.eligible(this,a)));
        }
        return result;
    }
    private interface Task { FirewallPolicy.Snapshot call()throws Exception; }
    private void refresh(){if(busy)return;run("正在核验规则…",()->RootNetworkFirewall.refresh(getApplicationContext()),true);}
    private void run(String message,Task task,boolean reload){
        if(busy||isFinishing()||isDestroyed())return;
        busy=true;state=new FirewallUiPolicy.ViewState(null,null);status.setText(message);status.setTextColor(TEXT);
        refresh.setEnabled(false);clear.setEnabled(false);diagnostic.setEnabled(false);render();
        WORK.execute(()->{
            FirewallPolicy.Snapshot next=null;Exception error=null;List<App> loaded=null;
            try{next=task.call();}catch(Exception e){error=e;}
            if(reload)try{loaded=loadApps();}catch(Exception e){if(error==null)error=e;else error.addSuppressed(e);next=null;}
            final FirewallUiPolicy.ViewState observed=new FirewallUiPolicy.ViewState(next,error);
            final List<App> result=loaded;final Exception failure=error;
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing())return;
                if(result!=null){apps.clear();apps.addAll(result);}
                busy=false;state=observed;refresh.setEnabled(true);clear.setEnabled(true);diagnostic.setEnabled(true);
                status.setTextColor(failure==null?TEXT:RED);
                status.setText(failure==null?"规则核验完成":"操作未完成 · 查看诊断");
                report=buildReport(failure);render();
            });
        });
    }
    private String buildReport(Exception failure){
        StringBuilder b=new StringBuilder("S-Tool 应用断网诊断\n");
        b.append("Android ").append(android.os.Build.VERSION.RELEASE).append(" / SDK ").append(android.os.Build.VERSION.SDK_INT).append('\n');
        b.append("Root: ").append(rootLabel()).append("\nIPv4: ").append(familyLabel(state.ipv4)).append("\nIPv6: ").append(familyLabel(state.ipv6)).append('\n');
        if(state.diagnosis!=null)b.append(state.diagnosis.summary()).append('\n');
        if(failure!=null){b.append("异常：").append(message(failure)).append('\n');if(failure.getCause()!=null)b.append("原因：").append(message(failure.getCause())).append('\n');}
        if(state.snapshot!=null)b.append("规则 UID 数：").append(state.snapshot.uids().size()).append('\n');
        b.append("仅报告 S-Tool 核验状态，不代表设备全部网络策略。");
        return b.toString();
    }
    private static String message(Throwable e){String s=e.getMessage();if(s==null)s=e.getClass().getSimpleName();return s.substring(0,Math.min(1500,s.length()));}
    private void showDiagnostic(){
        if(busy)return;final String copy=report;
        new AlertDialog.Builder(this).setTitle("防火墙诊断").setMessage(copy).setNegativeButton("关闭",null).setPositiveButton("复制报告",(d,w)->{
            ClipboardManager clipboard=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            if(clipboard!=null){clipboard.setPrimaryClip(ClipData.newPlainText("S-Tool 防火墙诊断",copy));Toast.makeText(this,"诊断已复制",Toast.LENGTH_SHORT).show();}
        }).show();
    }
    private String rootLabel(){return busy?"核验中":state.root==FirewallUiPolicy.Root.VERIFIED?"已核验":state.root==FirewallUiPolicy.Root.NOT_VERIFIED?"未取得权限":"未知";}
    private String familyLabel(FirewallUiPolicy.Family f){return busy?"核验中":f==FirewallUiPolicy.Family.VERIFIED?"已核验":f==FirewallUiPolicy.Family.FAILED?"核验失败":"未知";}
    private FirewallUiPolicy.AppState appState(App a){return state.app(a.uid,a.eligible,RootNetworkFirewall.owned(this,a.uid,a.pkg));}
    private void render(){
        if(list==null)return;
        rootState.setText(rootLabel());rootState.setTextColor(!busy&&state.root==FirewallUiPolicy.Root.VERIFIED?GREEN:!busy&&state.root==FirewallUiPolicy.Root.NOT_VERIFIED?RED:GRAY);
        v4State.setText(familyLabel(state.ipv4));v6State.setText(familyLabel(state.ipv6));
        v4State.setTextColor(familyColor(state.ipv4));v6State.setTextColor(familyColor(state.ipv6));
        int eligible=0,blocked=0,abnormal=0;Set<Integer> associated=new HashSet<>();
        for(App a:apps){
            if(a.eligible)eligible++;
            FirewallUiPolicy.AppState s=appState(a);
            if(s==FirewallUiPolicy.AppState.BLOCKED)blocked++;
            if(s==FirewallUiPolicy.AppState.PARTIAL||s==FirewallUiPolicy.AppState.UNOWNED){if(associated.add(a.uid))abnormal++;}
            else if(s==FirewallUiPolicy.AppState.BLOCKED)associated.add(a.uid);
        }
        if(state.snapshot!=null)for(int uid:state.snapshot.uids())if(!associated.contains(uid))abnormal++;
        counts.setText("已断网 "+(state.snapshot==null?"—":blocked)+" · 异常 "+(state.snapshot==null?"—":abnormal)+" · 可管理 "+eligible);
        for(int i=0;i<filters.size();i++)ToolUi.filterSelection(filters.get(i),i==filter);
        list.removeAllViews();String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<App> shown=new ArrayList<>();Map<String,FirewallUiPolicy.AppState> states=new HashMap<>();
        for(App a:apps){
            FirewallUiPolicy.AppState s=appState(a);states.put(a.pkg,s);
            boolean match=filter==0||filter==1&&s==FirewallUiPolicy.AppState.BLOCKED||filter==2&&(s==FirewallUiPolicy.AppState.PARTIAL||s==FirewallUiPolicy.AppState.UNOWNED||s==FirewallUiPolicy.AppState.UNKNOWN)||filter==3&&(s==FirewallUiPolicy.AppState.NO_RULE||s==FirewallUiPolicy.AppState.PROTECTED);
            if(match&&(a.label.toLowerCase(Locale.ROOT).contains(q)||a.pkg.toLowerCase(Locale.ROOT).contains(q)))shown.add(a);
        }
        shown.sort((a,b)->{int order=Integer.compare(rank(states.get(a.pkg)),rank(states.get(b.pkg)));return order!=0?order:a.label.compareToIgnoreCase(b.label);});
        int n=0;
        for(App a:shown){
            if(n>=limit)break;
            FirewallUiPolicy.AppState s=states.get(a.pkg);
            boolean canChange=state.canChange(s,busy),restore=s==FirewallUiPolicy.AppState.BLOCKED||s==FirewallUiPolicy.AppState.PARTIAL;
            LinearLayout r=row();r.setPadding(dp(10),dp(5),dp(10),dp(5));r.setBackground(ToolUi.surface(this));r.setMinimumHeight(dp(56));
            ImageView icon=new ImageView(this);try{icon.setImageDrawable(getPackageManager().getApplicationIcon(a.pkg));}catch(Exception ignored){}r.addView(icon,new LinearLayout.LayoutParams(dp(32),dp(32)));
            LinearLayout copy=column();copy.addView(text(a.label,14,TEXT,true));add(copy,text(description(s),11,rank(s)<2?RED:GRAY,false),2);
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);cp.leftMargin=dp(9);r.addView(copy,cp);
            Button action=button(canChange?(restore?"恢复联网":"断网"):"不可操作");ToolUi.styleButton(action,canChange&&!restore);action.setEnabled(canChange);
            action.setOnClickListener(v->{
                if(busy||!state.canChange(appState(a),false))return;
                if(restore)run("正在恢复 "+a.label,()->RootNetworkFirewall.setForApp(getApplicationContext(),a.pkg,a.uid,false),false);
                else new AlertDialog.Builder(this).setTitle("断网："+a.label).setMessage("将拒绝此应用 UID 的 IPv4 与 IPv6 出站 IP 流量，可能导致消息、同步和在线功能失效。").setNegativeButton("取消",null).setPositiveButton("断网",(d,w)->{
                    if(!busy&&state.canChange(appState(a),false)&&appState(a)==FirewallUiPolicy.AppState.NO_RULE)
                        run("正在断网 "+a.label,()->RootNetworkFirewall.setForApp(getApplicationContext(),a.pkg,a.uid,true),false);
                }).show();
            });
            r.addView(action,new LinearLayout.LayoutParams(dp(88),-2));add(list,r,5);n++;
        }
        if(n==0)add(list,text(busy?"正在检查…":"没有符合条件的应用",13,GRAY,false),8);
        if(n<shown.size()){Button more=button("显示更多（剩余 "+(shown.size()-n)+"）");more.setOnClickListener(v->{limit+=40;render();});add(list,more,6);}
    }
    private int familyColor(FirewallUiPolicy.Family f){return busy?GRAY:f==FirewallUiPolicy.Family.VERIFIED?GREEN:f==FirewallUiPolicy.Family.FAILED?RED:GRAY;}
    private static int rank(FirewallUiPolicy.AppState s){return s==FirewallUiPolicy.AppState.BLOCKED?0:s==FirewallUiPolicy.AppState.PARTIAL||s==FirewallUiPolicy.AppState.UNOWNED?1:2;}
    private static String description(FirewallUiPolicy.AppState s){
        switch(s){case BLOCKED:return "IPv4 / IPv6 已断网";case PARTIAL:return "部分规则或核验异常";case UNOWNED:return "归属不明 · 请使用全部恢复";case PROTECTED:return "受保护 · 不允许断网";case NO_RULE:return "未设置 S-Tool 断网规则";default:return "规则未知 · 请先刷新";}
    }
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private LinearLayout card(){return ToolUi.card(this);}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setTypeface(Typeface.DEFAULT,bold?Typeface.BOLD:Typeface.NORMAL);return t;}
    private Button button(String s){Button b=new Button(this);b.setText(s);ToolUi.styleButton(b,false);b.setMinWidth(0);return b;}
    private GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private void add(LinearLayout parent,View child,int margin){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(margin);parent.addView(child,p);}
}
