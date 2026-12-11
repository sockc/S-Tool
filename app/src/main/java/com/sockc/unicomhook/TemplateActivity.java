package com.sockc.unicomhook;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.util.*;

/** Local template manager. An optional explicit target permits one-app application. */
public final class TemplateActivity extends ToolActivity {
    static final String EXTRA_TARGET="template_target";
    private TemplateStore store;
    private SharedPreferences features;
    private boolean bridge;
    private String target,targetLabel;
    private LinearLayout body;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);ToolUi.window(this);
        store=new TemplateStore(this);
        FeaturePrefs.OpenResult open=FeaturePrefs.open(this);features=open.preferences;bridge=open.crossProcessAvailable;
        target=getIntent().getStringExtra(EXTRA_TARGET);
        if(target!=null){
            if(!TemplatePolicy.eligible(target)||!installed()){toast("此应用不支持模板");finish();return;}
            try{targetLabel=getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(target,0)).toString();}
            catch(Exception e){targetLabel=target;}
        }
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(ToolUi.color(this,ToolUi.BG));
        body=ToolUi.column(this);body.setPadding(dp(16),dp(12),dp(16),dp(18));scroll.addView(body);setContentView(scroll);render();
    }
    private int dp(int n){return ToolUi.dp(this,n);}
    private boolean installed(){
        try{getPackageManager().getApplicationInfo(target,0);return true;}
        catch(Exception e){return false;}
    }
    private void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    private TextView text(String value,int size,int color,boolean bold){return ToolUi.text(this,value,size,color,bold?Typeface.BOLD:Typeface.NORMAL);}
    private void add(View v,int margin){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(margin);body.addView(v,p);
    }
    private void render(){
        body.removeAllViews();
        TextView back=text("‹ 返回",15,ToolUi.ACCENT,true);back.setMinHeight(dp(48));back.setGravity(android.view.Gravity.CENTER_VERTICAL);
        back.setOnClickListener(v->finish());back.setFocusable(true);add(back,0);
        add(text("配置模板",25,ToolUi.TEXT,true),4);
        add(text(target==null?"管理本机模板 · 在应用详情中应用":"当前应用："+targetLabel+" · "+target,13,ToolUi.MUTED,false),4);
        LinearLayout actions=ToolUi.group(this);
        ToolUi.addEntry(actions,ToolUi.entry(this,"settings","新建自定义模板","选择要启用的通用广告与隐私功能",()->edit(null,Collections.emptySet(),"")).root);
        if(target!=null)ToolUi.addEntry(actions,ToolUi.entry(this,"export","保存当前应用配置","仅保存已选择的模板支持项目",()->{
            Set<String> caps=TemplatePolicy.capture(features.getAll(),target);
            if(caps.isEmpty()){toast("当前应用暂无可保存的模板配置");return;}
            edit(null,caps,targetLabel.length()>TemplatePolicy.MAX_NAME?targetLabel.substring(0,TemplatePolicy.MAX_NAME):targetLabel);
        }).root);
        add(actions,12);
        add(text("应用模板只补充启用项，不关闭原有功能，不修改全局开关、Scope、断网或专项配置。全局关闭的项目只保存选择，不会立即生效。",12,ToolUi.MUTED,false),10);
        add(ToolUi.heading(this,"我的模板"),16);
        LinearLayout rows=ToolUi.group(this);
        try{
            List<TemplateStore.Template> templates=store.read();
            if(templates.isEmpty()){
                TextView empty=text("暂无模板，点击上方新建",13,ToolUi.MUTED,false);empty.setPadding(dp(4),dp(12),dp(4),dp(12));rows.addView(empty);
            }
            for(TemplateStore.Template t:templates)ToolUi.addEntry(rows,ToolUi.entry(this,"apps",t.name,t.caps.size()+" 项功能 · 点击查看或管理",()->options(t)).root);
        }catch(Exception e){rows.addView(text("模板读取失败，原数据未覆盖。",13,ToolUi.DANGER,false));}
        add(rows,6);
    }
    private void options(TemplateStore.Template t){
        String[] options=target==null?new String[]{"查看 / 编辑","删除模板"}:new String[]{"应用到 "+targetLabel,"查看 / 编辑","删除模板"};
        new AlertDialog.Builder(this).setTitle(t.name).setItems(options,(d,w)->{
            if(target!=null&&w==0){preview(t);return;}
            if(w==(target==null?0:1))edit(t.id,t.caps,t.name);
            else new AlertDialog.Builder(this).setTitle("删除模板？").setMessage("仅删除模板，不改变已经应用到其他 APP 的配置。")
                    .setNegativeButton("取消",null).setPositiveButton("删除",(dialog,which)->{
                        try{store.delete(t.id);render();}catch(Exception e){toast("删除失败："+e.getMessage());}
                    }).show();
        }).setNegativeButton("取消",null).show();
    }
    private void edit(String id,Collection<String> initial,String name){
        List<String> caps=TemplatePolicy.allowed();String[] labels=new String[caps.size()];boolean[] chosen=new boolean[caps.size()];
        for(int i=0;i<caps.size();i++){labels[i]=FeatureRegistry.universalCapabilityTitle(caps.get(i));chosen[i]=initial.contains(caps.get(i));}
        new AlertDialog.Builder(this).setTitle("选择模板功能").setMultiChoiceItems(labels,chosen,(d,w,on)->chosen[w]=on)
                .setNegativeButton("取消",null).setPositiveButton("下一步",(d,w)->{
                    Set<String> selected=new LinkedHashSet<>();for(int i=0;i<caps.size();i++)if(chosen[i])selected.add(caps.get(i));
                    if(selected.isEmpty()){toast("请选择至少一项功能");return;}
                    EditText field=new EditText(this);field.setSingleLine(true);field.setText(name);ToolUi.styleInput(field);
                    LinearLayout fields=ToolUi.column(this);fields.setPadding(dp(20),dp(8),dp(20),dp(4));fields.addView(field);
                    AlertDialog dialog=new AlertDialog.Builder(this).setTitle("模板名称").setView(fields)
                            .setNegativeButton("取消",null).setPositiveButton("保存",null).create();
                    dialog.setOnShowListener(ignored->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                        try{store.save(id,field.getText().toString(),selected);dialog.dismiss();render();toast("模板已保存");}
                        catch(Exception e){field.setError(e.getMessage()==null?"保存失败":e.getMessage());}
                    }));dialog.show();
                }).show();
    }
    private void preview(TemplateStore.Template t){
        if(!bridge||!ConfigProvider.isAvailable(this)){toast("配置桥不可用，无法应用模板");return;}
        if(!installed()){toast("目标应用已不存在");return;}
        TemplatePolicy.Preview p=TemplatePolicy.preview(features.getAll(),target,t.caps);
        StringBuilder message=new StringBuilder("目标：").append(targetLabel).append("\n模板：").append(t.name).append("\n\n");
        for(String cap:t.caps){
            String key=FeatureRegistry.universalAppKey(cap,target);
            message.append(p.changes.containsKey(key)?"新增选择 · ":"已选择 · ").append(FeatureRegistry.universalCapabilityTitle(cap));
            if(p.pendingGlobal.contains(cap))message.append("（全局关闭）");
            message.append("\n");
        }
        message.append("\n仅新增 ").append(p.changes.size()).append(" 项逐应用选择；不修改全局、Scope 或现有其他配置。");
        if(!p.pendingGlobal.isEmpty())message.append("\n全局关闭的项目不会立即生效。");
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("应用模板预览").setMessage(message.toString()).setNegativeButton("关闭",null);
        if(!p.changes.isEmpty())dialog.setPositiveButton("确认应用",(d,w)->apply(t,p));
        dialog.show();
    }
    private void apply(TemplateStore.Template t,TemplatePolicy.Preview expected){
        try{
            if(!installed()||!bridge||!ConfigProvider.isAvailable(this))throw new IllegalStateException("应用或配置桥状态已改变");
            TemplateStore.Template latest=null;
            for(TemplateStore.Template row:store.read())if(row.id.equals(t.id))latest=row;
            if(latest==null||!latest.caps.equals(t.caps))throw new IllegalStateException("模板已改变，请重新预览");
            TemplatePolicy.Preview now=TemplatePolicy.preview(features.getAll(),target,t.caps);
            if(!now.changes.equals(expected.changes)||!now.pendingGlobal.equals(expected.pendingGlobal))
                throw new IllegalStateException("应用配置已改变，请重新预览");
            SharedPreferences.Editor editor=features.edit();
            for(Map.Entry<String,Boolean> entry:now.changes.entrySet())editor.putBoolean(entry.getKey(),entry.getValue());
            if(!editor.putLong(FeaturePrefs.KEY_LAST_CHANGED_AT,System.currentTimeMillis()).commit())throw new IllegalStateException("配置保存失败");
            toast("已新增 "+now.changes.size()+" 项选择；请在应用详情检查 Scope 并重启目标 APP");
        }catch(Exception e){toast("应用失败："+e.getMessage());}
    }
}
