package com.sockc.unicomhook;

import android.app.Activity;
import android.app.AlertDialog;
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

public final class NetworkFirewallActivity extends Activity {
    private static final int BG=0xfff1f6fd,TEXT=0xff142339,BLUE=0xff1667ee,GRAY=0xff676d78,RED=0xffb42318,GREEN=0xff1a8f56;
    private static final ExecutorService WORK=Executors.newSingleThreadExecutor();
    private static final class App {
        final String pkg,label; final int uid; final boolean eligible;
        App(String p,String l,int u,boolean e){pkg=p;label=l;uid=u;eligible=e;}
    }
    private final List<App> apps=new ArrayList<>();
    private FirewallPolicy.Snapshot state;
    private LinearLayout list;
    private TextView status;
    private EditText search;
    private Button refresh,clear;
    private boolean busy;
    private int limit=60;

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        getWindow().setStatusBarColor(Color.WHITE);getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        LinearLayout root=column();root.setBackgroundColor(BG);root.setPadding(dp(16),dp(12),dp(16),dp(24));scroll.addView(root);
        TextView back=text("‹ 返回",15,BLUE,true);back.setPadding(0,dp(8),0,dp(8));back.setOnClickListener(v->finish());root.addView(back);
        root.addView(text("应用断网",27,TEXT,true));
        add(root,text("Root 防火墙 · Wi-Fi / 移动数据 · IPv4 / IPv6",13,GRAY,false),6);
        LinearLayout card=card();status=text("尚未检查 Root 和规则",15,TEXT,true);card.addView(status);
        add(card,text("只修改 S-Tool 专用规则。应用自身 UID 的 IP 流量会被拒绝；不接管 VPN、不改变全局网络。重启后需重新检查并手动启用。",12,GRAY,false),7);
        LinearLayout controls=row();refresh=button("检查 / 刷新");refresh.setOnClickListener(v->refresh());
        clear=button("解除全部断网");clear.setTextColor(RED);clear.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("解除全部 S-Tool 断网").setMessage("仅移除本工具创建的 IPv4 / IPv6 规则，其他防火墙规则不变。").setNegativeButton("取消",null).setPositiveButton("解除",(dialog,w)->run("正在恢复联网…",()->RootNetworkFirewall.clear(getApplicationContext()))).show());
        controls.addView(refresh,new LinearLayout.LayoutParams(0,-2,1));controls.addView(clear,new LinearLayout.LayoutParams(0,-2,1));add(card,controls,8);add(root,card,12);
        search=new EditText(this);search.setSingleLine(true);search.setTextSize(14);search.setHint("搜索应用名称或包名");search.setPadding(dp(12),dp(10),dp(12),dp(10));search.setBackground(round(Color.WHITE,12));add(root,search,12);
        list=column();add(root,list,8);
        root.setFocusableInTouchMode(true);setContentView(scroll);root.requestFocus();
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){limit=60;render();}public void afterTextChanged(Editable e){}});
        loadApps();String initial=getIntent().getStringExtra("initial_package");if(initial!=null)search.setText(initial);refresh();
    }
    private void loadApps(){
        apps.clear();
        for(ApplicationInfo a:getPackageManager().getInstalledApplications(0)){
            if(a.packageName.equals(getPackageName())||(a.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0)continue;
            String label=String.valueOf(a.loadLabel(getPackageManager()));
            apps.add(new App(a.packageName,label,a.uid,RootNetworkFirewall.eligible(this,a)));
        }
    }
    private interface Task { FirewallPolicy.Snapshot call()throws Exception; }
    private void refresh(){if(busy)return;loadApps();run("正在读取防火墙规则…",()->RootNetworkFirewall.refresh(getApplicationContext()));}
    private void run(String message,Task task){
        if(busy)return;busy=true;status.setText(message);refresh.setEnabled(false);clear.setEnabled(false);render();
        WORK.execute(()->{
            FirewallPolicy.Snapshot next=null;String error=null;
            try{next=task.call();}catch(Exception e){error=e.getMessage();if(error==null)error=e.getClass().getSimpleName();}
            final FirewallPolicy.Snapshot result=next;final String failure=error;
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing())return;
                busy=false;state=result;refresh.setEnabled(true);clear.setEnabled(true);
                if(result==null){status.setTextColor(RED);status.setText("状态未知： "+failure+"。可尝试解除全部断网或重启设备。");}
                else{
                    status.setTextColor(TEXT);int both=0,partial=0,unknown=0;
                    for(int uid:result.uids()){
                        if(result.blocked(uid))both++;else partial++;
                        boolean known=false;for(App a:apps)if(a.uid==uid&&a.eligible&&RootNetworkFirewall.owned(this,uid,a.pkg)){known=true;break;}
                        if(!known)unknown++;
                    }
                    status.setText("规则已确认 "+both+" 个 UID"+(partial>0?" · "+partial+" 个部分/顺序异常":"")+(unknown>0?" · "+unknown+" 个未关联规则，请恢复":""));
                }
                render();
            });
        });
    }
    private void render(){
        if(list==null)return;list.removeAllViews();String q=search==null?"":search.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<App> shown=new ArrayList<>();
        for(App a:apps)if(a.label.toLowerCase(Locale.ROOT).contains(q)||a.pkg.toLowerCase(Locale.ROOT).contains(q))shown.add(a);
        shown.sort((a,b)->{int order=Boolean.compare(state!=null&&state.any(b.uid),state!=null&&state.any(a.uid));return order!=0?order:a.label.compareToIgnoreCase(b.label);});
        int n=0;boolean others=false;int managed=0;for(App a:shown)if(state!=null&&state.any(a.uid))managed++;
        for(App a:shown){
            if(n>=Math.max(limit,managed))break;
            boolean any=state!=null&&state.any(a.uid),both=state!=null&&state.blocked(a.uid);
            boolean owned=any&&RootNetworkFirewall.owned(this,a.uid,a.pkg);
            if(!any&&!others){add(list,text("其他应用",13,GRAY,true),12);others=true;}
            LinearLayout r=row();r.setPadding(dp(11),dp(10),dp(11),dp(10));r.setBackground(round(Color.WHITE,14));
            ImageView icon=new ImageView(this);try{icon.setImageDrawable(getPackageManager().getApplicationIcon(a.pkg));}catch(Exception ignored){}r.addView(icon,new LinearLayout.LayoutParams(dp(36),dp(36)));
            LinearLayout copy=column();copy.addView(text(a.label,15,TEXT,true));
            String desc=!a.eligible?"受保护 · 系统或共享 UID":state==null?"规则未知":any&&!owned?"规则归属不明，请解除":both?"IPv4 / IPv6 规则已确认":any?"部分规则或优先级异常":"未设置断网规则";
            add(copy,text(desc,11,any?RED:GRAY,false),3);
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);cp.leftMargin=dp(10);r.addView(copy,cp);
            Button action=button(any?"恢复联网":"断网");action.setTextColor(any?GREEN:BLUE);
            action.setEnabled(!busy&&state!=null&&(any||a.eligible));
            action.setOnClickListener(v->{if(any)run("正在恢复 "+a.label,()->RootNetworkFirewall.set(getApplicationContext(),a.pkg,a.uid,false));
                else new AlertDialog.Builder(this).setTitle("断网："+a.label).setMessage("将拒绝此应用 UID 的 IPv4 与 IPv6 出站 IP 流量，可能导致消息、同步和在线功能失效。").setNegativeButton("取消",null).setPositiveButton("断网",(dialog,w)->run("正在断网 "+a.label,()->RootNetworkFirewall.set(getApplicationContext(),a.pkg,a.uid,true))).show();});
            r.addView(action,new LinearLayout.LayoutParams(dp(92),-2));add(list,r,6);n++;
        }
        if(n==0)add(list,text("没有符合条件的应用",13,GRAY,false),8);
        if(n<shown.size()){Button more=button("显示更多（剩余 "+(shown.size()-n)+"）");more.setOnClickListener(v->{limit=Math.max(limit,managedCount())+60;render();});add(list,more,8);}
    }
    private int managedCount(){int n=0;for(App a:apps)if(state!=null&&state.any(a.uid))n++;return n;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private LinearLayout card(){LinearLayout l=column();l.setPadding(dp(14),dp(14),dp(14),dp(14));l.setBackground(round(Color.WHITE,17));return l;}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setTypeface(Typeface.DEFAULT,bold?Typeface.BOLD:Typeface.NORMAL);return t;}
    private Button button(String s){Button b=new Button(this);b.setText(s);b.setTextColor(BLUE);b.setAllCaps(false);b.setTextSize(12);return b;}
    private GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private void add(LinearLayout parent,View child,int margin){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(margin);parent.addView(child,p);}
}
