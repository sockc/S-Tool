package com.sockc.unicomhook;

import android.app.AlertDialog;
import android.os.Bundle;
import android.graphics.Typeface;
import android.text.TextWatcher;
import android.text.Editable;
import android.view.View;
import android.widget.*;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

/** Manual, explicit freeze for initial device validation; no automatic jobs yet. */
public final class FreezeActivity extends ToolActivity {
    private static final ExecutorService WORK=Executors.newSingleThreadExecutor();
    private LinearLayout body,rows;
    private EditText search;
    private TextView status;
    private List<RootFreeze.Target> apps=Collections.emptyList();
    private final Map<String,FreezePolicy.State> observed=new HashMap<>();
    private boolean busy,resumed;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);ToolUi.window(this);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(ToolUi.color(this,ToolUi.BG));
        body=ToolUi.column(this);body.setPadding(dp(16),dp(12),dp(16),dp(16));scroll.addView(body);setContentView(scroll);
        TextView back=label("‹ 返回",15,ToolUi.ACCENT,true);back.setMinHeight(dp(48));back.setGravity(android.view.Gravity.CENTER_VERTICAL);back.setFocusable(true);back.setOnClickListener(v->finish());add(back,0);
        add(label("应用冻结",25,ToolUi.TEXT,true),4);
        add(label("彩色图标 · Root 强行停止 · 点击原图标即可重新启动",13,ToolUi.MUTED,false),5);
        add(label("仅手动操作已选应用，不解除 Thanox 的挂起。冻结期间通知、同步、下载、收款提醒可能中断。",12,ToolUi.MUTED,false),8);
        search=new EditText(this);search.setSingleLine(true);search.setHint("搜索应用名称或包名");ToolUi.styleInput(search);add(search,10);
        status=label("正在读取应用…",12,ToolUi.MUTED,false);add(status,5);
        rows=ToolUi.group(this);add(rows,6);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){render();}
            public void afterTextChanged(Editable e){}
        });
        load();
    }
    @Override protected void onResume(){super.onResume();resumed=true;}
    @Override protected void onPause(){resumed=false;super.onPause();}
    private int dp(int n){return ToolUi.dp(this,n);}
    private TextView label(String t,int size,int token,boolean bold){return ToolUi.text(this,t,size,token,bold?Typeface.BOLD:Typeface.NORMAL);}
    private void add(View v,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);body.addView(v,p);}
    private boolean alive(){return !isFinishing()&&!isDestroyed();}
    private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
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
    private void render(){
        rows.removeAllViews();
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);int count=0;
        for(RootFreeze.Target app:apps){
            if(!app.label.toLowerCase(Locale.ROOT).contains(q)&&!app.pkg.toLowerCase(Locale.ROOT).contains(q))continue;
            count++;
            ToolUi.addEntry(rows,ToolUi.entry(this,"apps",app.label,app.pkg+" · "+describe(observed.get(app.pkg)),()->run(app,false)).root);
        }
        status.setText((busy?"操作中… · ":"")+"可管理 "+apps.size()+" 个第三方应用 · 显示 "+count+" 个");
        if(count==0)rows.addView(label("没有匹配应用",13,ToolUi.MUTED,false));
    }
    private void run(RootFreeze.Target target,boolean stop){
        if(busy||!resumed)return;
        busy=true;render();
        WORK.execute(()->{
            FreezePolicy.State state=FreezePolicy.State.UNKNOWN;String error=null;
            try{state=stop?RootFreeze.stop(getApplicationContext(),target):RootFreeze.inspect(getApplicationContext(),target);}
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
