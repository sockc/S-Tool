package com.sockc.unicomhook;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.Intent;
import android.net.Uri;
import java.io.*;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.text.Editable;
import android.text.TextWatcher;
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
    private static final int TEMPLATE_EXPORT=8811,TEMPLATE_IMPORT=8812;
    private boolean fileBusy,resumed;
    private Map<String,Set<String>> pendingImport;
    @Override protected void onResume(){
        super.onResume();resumed=true;
        if(body!=null){render();if(pendingImport!=null){Map<String,Set<String>> data=pendingImport;pendingImport=null;previewImport(data);}}
    }
    @Override protected void onPause(){resumed=false;super.onPause();}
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
        add(text(target==null?"管理本机模板 · 批量应用到多个 APP":"当前应用："+targetLabel+" · "+target,13,ToolUi.MUTED,false),4);
        LinearLayout actions=ToolUi.group(this);
        ToolUi.addEntry(actions,ToolUi.entry(this,"settings","新建自定义模板","选择要启用的通用广告与隐私功能",()->edit(null,Collections.emptySet(),"")).root);
        if(target!=null)ToolUi.addEntry(actions,ToolUi.entry(this,"export","保存当前应用配置","仅保存已选择的模板支持项目",()->{
            Set<String> caps=TemplatePolicy.capture(features.getAll(),target);
            if(caps.isEmpty()){toast("当前应用暂无可保存的模板配置");return;}
            edit(null,caps,targetLabel.length()>TemplatePolicy.MAX_NAME?targetLabel.substring(0,TemplatePolicy.MAX_NAME):targetLabel);
        }).root);
        add(actions,12);
        add(text("应用模板只补充启用项，不关闭原有功能，不修改全局开关、Scope、断网或专项配置。全局关闭的项目只保存选择，不会立即生效。",12,ToolUi.MUTED,false),10);
        add(ToolUi.heading(this,"内置模板"),16);
        LinearLayout builtins=ToolUi.group(this);
        for(Map.Entry<String,Set<String>> entry:TemplatePolicy.builtIns().entrySet()){
            final String name=entry.getKey();final Set<String> caps=entry.getValue();
            ToolUi.addEntry(builtins,ToolUi.entry(this,"shield",name,caps.size()+" 项功能 · 点击应用或另存",()->builtinOptions(name,caps)).root);
        }
        add(builtins,6);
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
        add(ToolUi.heading(this,"模板备份与恢复"),16);
        LinearLayout backup=ToolUi.group(this);
        ToolUi.addEntry(backup,ToolUi.entry(this,"export","导出自定义模板","仅包含模板名称和功能选择",()->chooseBackup(true)).root);
        ToolUi.addEntry(backup,ToolUi.entry(this,"import","导入模板","预览后合并；同名冲突保留本机",()->chooseBackup(false)).root);
        add(backup,6);
        add(text("模板文件独立于原有功能配置备份；内置模板无需导出。导入模板不会应用到任何 APP。",12,ToolUi.MUTED,false),8);
    }
    private void chooseBackup(boolean export){
        if(fileBusy)return;
        Intent intent=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType(export?"text/plain":"*/*");
        if(export)intent.putExtra(Intent.EXTRA_TITLE,"S-Tool-templates-"+new java.text.SimpleDateFormat("yyyyMMdd-HHmmss",Locale.ROOT).format(new Date())+".txt");
        try{startActivityForResult(intent,export?TEMPLATE_EXPORT:TEMPLATE_IMPORT);}
        catch(Exception e){toast("无法打开系统文件选择器");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=TEMPLATE_EXPORT&&request!=TEMPLATE_IMPORT)return;
        if(result!=RESULT_OK||data==null||data.getData()==null||fileBusy)return;
        Uri uri=data.getData();
        if(!"content".equals(uri.getScheme())){toast("仅支持系统文档 URI");return;}
        boolean export=request==TEMPLATE_EXPORT;
        final Map<String,Set<String>> snapshot;
        try{snapshot=export?store.snapshot():Collections.emptyMap();}
        catch(Exception e){toast("无法读取本机模板");return;}
        fileBusy=true;
        new Thread(()->{
            Map<String,Set<String>> imported=null;String error=null;
            try{
                if(export){
                    byte[] bytes=TemplateBackupPolicy.encode(snapshot);
                    try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                        if(out==null)throw new IOException("无法打开文件");
                        out.write(bytes);out.flush();
                    }
                }else{
                    try(InputStream in=getContentResolver().openInputStream(uri)){
                        if(in==null)throw new IOException("无法打开文件");
                        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;
                        while((n=in.read(buffer))!=-1){
                            if(n==0||out.size()+n>TemplateBackupPolicy.MAX_BYTES)throw new IOException("文件过大或读取异常");
                            out.write(buffer,0,n);
                        }
                        imported=TemplateBackupPolicy.decode(out.toByteArray());
                    }
                }
            }catch(Exception e){error=e instanceof IllegalArgumentException?e.getMessage():"模板文件读写失败";}
            final String failure=error;final Map<String,Set<String>> loaded=imported;
            runOnUiThread(()->{
                fileBusy=false;if(isFinishing()||isDestroyed())return;
                if(failure!=null){toast(failure);return;}
                if(export)toast("已导出 "+snapshot.size()+" 个自定义模板");
                else if(resumed)previewImport(loaded);else pendingImport=loaded;
            });
        },"S-Tool-TemplateBackup").start();
    }
    private void previewImport(Map<String,Set<String>> imported){
        try{
            TemplateBackupPolicy.Plan plan=TemplateBackupPolicy.merge(store.snapshot(),imported);
            StringBuilder message=new StringBuilder("文件包含 ").append(imported.size()).append(" 个模板。\n新增 ").append(plan.additions.size())
                    .append(" · 相同跳过 ").append(plan.identical.size()).append(" · 同名冲突 ").append(plan.conflicts.size()).append("\n");
            for(Map.Entry<String,Set<String>> row:plan.additions.entrySet())
                message.append("\n新增：").append(row.getKey()).append("（").append(row.getValue().size()).append(" 项）");
            for(String name:plan.identical)message.append("\n跳过相同：").append(name);
            for(String name:plan.conflicts)message.append("\n保留本机：").append(name).append("（同名不同配置）");
            message.append("\n\n导入不会覆盖本机模板，也不会应用到任何 APP。");
            AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("导入模板预览").setMessage(message.toString()).setNegativeButton("关闭",null);
            if(!plan.additions.isEmpty())dialog.setPositiveButton("确认导入",(d,w)->{
                try{int count=store.merge(imported,plan);render();toast("已导入 "+count+" 个模板");}
                catch(Exception e){toast("导入失败："+e.getMessage());}
            });
            dialog.show();
        }catch(Exception e){toast("无法导入："+e.getMessage());}
    }
    private void builtinOptions(String name,Set<String> caps){
        new AlertDialog.Builder(this).setTitle(name).setItems(new String[]{target==null?"选择应用并批量应用":"应用到 "+targetLabel,"另存为自定义模板"},(d,w)->{
            if(w==0)startApply(null,name,caps);else edit(null,caps,name+"（自定义）");
        }).setNegativeButton("取消",null).show();
    }
    private void options(TemplateStore.Template t){
        String[] options={target==null?"选择应用并批量应用":"应用到 "+targetLabel,"查看 / 编辑","删除模板"};
        new AlertDialog.Builder(this).setTitle(t.name).setItems(options,(d,w)->{
            if(w==0){startApply(t.id,t.name,t.caps);return;}
            if(w==1)edit(t.id,t.caps,t.name);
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
    private static final class Target {
        final String pkg,label;final int uid;final long installedAt;
        Target(PackageInfo info,String label){
            pkg=info.packageName;this.label=label;uid=info.applicationInfo.uid;installedAt=info.firstInstallTime;
        }
        boolean same(Target other){return other!=null&&pkg.equals(other.pkg)&&uid==other.uid&&installedAt==other.installedAt;}
    }
    private Target resolveTarget(String pkg,boolean thirdPartyOnly){
        if(!TemplatePolicy.eligible(pkg)||pkg.equals(getPackageName()))return null;
        try{
            PackageInfo info=getPackageManager().getPackageInfo(pkg,0);
            ApplicationInfo app=info.applicationInfo;
            if(app==null||thirdPartyOnly&&(app.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0)return null;
            return new Target(info,app.loadLabel(getPackageManager()).toString());
        }catch(Exception e){return null;}
    }
    private List<Target> candidates(){
        List<Target> out=new ArrayList<>();
        for(ApplicationInfo app:getPackageManager().getInstalledApplications(0)){
            Target item=resolveTarget(app.packageName,true);if(item!=null)out.add(item);
        }
        java.text.Collator collator=java.text.Collator.getInstance(Locale.SIMPLIFIED_CHINESE);
        out.sort((a,b)->{int order=collator.compare(a.label,b.label);return order!=0?order:a.pkg.compareTo(b.pkg);});
        return out;
    }
    private boolean available(){return bridge&&ConfigProvider.isAvailable(this);}
    private void startApply(String id,String name,Set<String> caps){
        if(!available()){toast("配置桥不可用，无法应用模板");return;}
        if(target!=null){
            Target item=resolveTarget(target,false);
            if(item==null){toast("目标应用已不存在");return;}
            preview(id,name,caps,Collections.singletonList(item));return;
        }
        selectApps(id,name,caps);
    }
    private void selectApps(String id,String name,Set<String> caps){
        List<Target> all=candidates();
        if(all.isEmpty()){toast("没有可批量设置的第三方应用");return;}
        Set<String> picked=new LinkedHashSet<>();
        LinearLayout content=ToolUi.column(this);content.setPadding(dp(16),dp(8),dp(16),dp(4));
        EditText search=new EditText(this);search.setSingleLine(true);search.setHint("搜索应用名称或包名");ToolUi.styleInput(search);content.addView(search);
        TextView count=text("",13,ToolUi.MUTED,false);content.addView(count);
        ListView list=new ListView(this);list.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        int height=Math.max(120,Math.min(320,getResources().getConfiguration().screenHeightDp/3));
        LinearLayout bulk=new LinearLayout(this);bulk.setGravity(android.view.Gravity.CENTER_VERTICAL);
        Button allVisible=new Button(this),clear=new Button(this);
        allVisible.setText("全选当前");clear.setText("清空选择");
        ToolUi.styleButton(allVisible,false);ToolUi.styleButton(clear,false);
        ToolUi.addPair(bulk,allVisible,clear);content.addView(bulk);
        CheckBox selectedOnly=new CheckBox(this);selectedOnly.setText("仅显示已选择");selectedOnly.setTextColor(ToolUi.color(this,ToolUi.TEXT));content.addView(selectedOnly);
        content.addView(list,new LinearLayout.LayoutParams(-1,dp(height)));
        List<Target> visible=new ArrayList<>();
        Runnable render=()->{
            String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
            visible.clear();List<String> labels=new ArrayList<>();
            for(Target item:all)if((!selectedOnly.isChecked()||picked.contains(item.pkg))&&(item.label.toLowerCase(Locale.ROOT).contains(q)||item.pkg.toLowerCase(Locale.ROOT).contains(q))){
                visible.add(item);labels.add(item.label+" · "+item.pkg);
            }
            list.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_list_item_multiple_choice,labels));
            list.clearChoices();
            for(int i=0;i<visible.size();i++)list.setItemChecked(i,picked.contains(visible.get(i).pkg));
            count.setText("已选择 "+picked.size()+" / "+TemplatePolicy.MAX_TARGETS+" 个 · 当前显示 "+visible.size()+" 个");
        };
        list.setOnItemClickListener((parent,view,position,rowId)->{
            String pkg=visible.get(position).pkg;
            if(list.isItemChecked(position)){
                if(picked.size()>=TemplatePolicy.MAX_TARGETS){list.setItemChecked(position,false);toast("最多选择 "+TemplatePolicy.MAX_TARGETS+" 个应用");}
                else picked.add(pkg);
            }else picked.remove(pkg);
            if(selectedOnly.isChecked())render.run();
            else count.setText("已选择 "+picked.size()+" / "+TemplatePolicy.MAX_TARGETS+" 个 · 当前显示 "+visible.size()+" 个");
        });
        selectedOnly.setOnCheckedChangeListener((v,on)->render.run());
        allVisible.setOnClickListener(v->{
            int added=0;
            for(Target item:visible)if(!picked.contains(item.pkg))added++;
            if(picked.size()+added>TemplatePolicy.MAX_TARGETS){toast("当前选择超过 50 个，请缩小搜索范围");return;}
            for(Target item:visible)picked.add(item.pkg);
            render.run();
        });
        clear.setOnClickListener(v->{picked.clear();render.run();});
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){render.run();}
            public void afterTextChanged(Editable e){}
        });
        render.run();
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("选择应用 · "+name).setView(content)
                .setNegativeButton("取消",null).setPositiveButton("预览",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(picked.isEmpty()){toast("请至少选择一个应用");return;}
            List<Target> chosen=new ArrayList<>();for(Target item:all)if(picked.contains(item.pkg))chosen.add(item);
            dialog.dismiss();preview(id,name,caps,chosen);
        }));
        dialog.show();
    }
    private TemplatePolicy.BatchPreview plan(List<Target> targets,Set<String> caps){
        List<String> packages=new ArrayList<>();Set<String> installed=new HashSet<>();
        for(Target item:targets){
            if(!item.same(resolveTarget(item.pkg,target==null)))throw new IllegalStateException("目标应用已卸载、重装或状态改变，请重新选择");
            packages.add(item.pkg);installed.add(item.pkg);
        }
        return TemplatePolicy.batch(features.getAll(),packages,installed,caps);
    }
    private void preview(String id,String name,Set<String> caps,List<Target> targets){
        if(!available()){toast("配置桥不可用");return;}
        try{
            TemplatePolicy.BatchPreview p=plan(targets,caps);
            StringBuilder message=new StringBuilder("模板：").append(name).append("\n目标：").append(targets.size()).append(" 个应用")
                    .append("\n需修改 ").append(p.changedApps).append(" 个应用 · 新增 ").append(p.changes.size()).append(" 项选择")
                    .append("\n全局关闭的选择：").append(p.pendingCount).append(" 项（不会立即生效）\n\n模板功能：\n");
            for(String cap:caps)message.append("· ").append(FeatureRegistry.universalCapabilityTitle(cap)).append("\n");
            message.append("\n逐应用预览：\n");
            for(Target item:targets){
                TemplatePolicy.Preview a=p.apps.get(item.pkg);
                message.append(item.label).append(" · ").append(item.pkg).append("\n新增 ").append(a.changes.size())
                        .append(" 项，已选 ").append(caps.size()-a.changes.size()).append(" 项");
                if(!a.pendingGlobal.isEmpty())message.append("，全局关闭 ").append(a.pendingGlobal.size()).append(" 项");
                message.append("\n");
                for(String cap:caps){
                    String key=FeatureRegistry.universalAppKey(cap,item.pkg);
                    if(a.changes.containsKey(key))message.append("  + ").append(FeatureRegistry.universalCapabilityTitle(cap))
                            .append(a.pendingGlobal.contains(cap)?"（全局关闭）":"").append("\n");
                }
            }
            message.append("\n只新增逐应用选择，不修改其他配置、全局开关、Scope 或断网规则。");
            AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("应用模板预览").setMessage(message.toString()).setNegativeButton("关闭",null);
            if(!p.changes.isEmpty())dialog.setPositiveButton("确认应用",(d,w)->apply(id,name,caps,targets,p));
            dialog.show();
        }catch(Exception e){toast("无法预览："+e.getMessage());}
    }
    private void apply(String id,String name,Set<String> caps,List<Target> targets,TemplatePolicy.BatchPreview expected){
        try{
            if(!available())throw new IllegalStateException("配置桥状态已改变");
            if(id!=null){
                TemplateStore.Template latest=null;
                for(TemplateStore.Template row:store.read())if(row.id.equals(id))latest=row;
                if(latest==null||!latest.name.equals(name)||!latest.caps.equals(caps))throw new IllegalStateException("模板已改变，请重新预览");
            }else if(!caps.equals(TemplatePolicy.builtIns().get(name)))throw new IllegalStateException("内置模板已改变");
            TemplatePolicy.BatchPreview now=plan(targets,caps);
            if(!now.sameAs(expected))throw new IllegalStateException("应用配置已改变，请重新预览");
            SharedPreferences.Editor editor=features.edit();
            for(Map.Entry<String,Boolean> entry:now.changes.entrySet())editor.putBoolean(entry.getKey(),entry.getValue());
            if(!editor.putLong(FeaturePrefs.KEY_LAST_CHANGED_AT,System.currentTimeMillis()).commit())throw new IllegalStateException("配置保存失败");
            new AlertDialog.Builder(this).setTitle("模板已应用")
                    .setMessage("已为 "+now.changedApps+" 个应用新增 "+now.changes.size()+" 项选择。\n全局关闭项目："+now.pendingCount+" 项。\n请检查目标应用的 Scope 授权并重启；配置保存不代表 Hook 已生效。")
                    .setPositiveButton("完成",null).show();
        }catch(Exception e){toast("应用失败："+e.getMessage());}
    }
}
