package com.sockc.unicomhook;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;

/** Separate local store; never part of the cross-process Hook configuration. */
final class TemplateStore {
    static final class Template {
        final String id,name;
        final Set<String> caps;
        Template(String id,String name,Collection<String> caps){
            this.id=id;this.name=TemplatePolicy.name(name);
            this.caps=Collections.unmodifiableSet(TemplatePolicy.validate(caps));
        }
    }
    private final SharedPreferences prefs;
    TemplateStore(Context c){prefs=c.getSharedPreferences("s_tool_templates",Context.MODE_PRIVATE);}
    List<Template> read() throws Exception {
        JSONArray data=new JSONArray(prefs.getString("templates","[]"));
        if(data.length()>TemplatePolicy.MAX_TEMPLATES)throw new IllegalStateException("模板数量异常");
        List<Template> out=new ArrayList<>();Set<String> ids=new HashSet<>(),names=new HashSet<>();
        for(int i=0;i<data.length();i++){
            JSONObject row=data.getJSONObject(i);
            String id=row.getString("id");UUID.fromString(id);
            JSONArray a=row.getJSONArray("caps");Set<String> caps=new LinkedHashSet<>();
            for(int j=0;j<a.length();j++)if(!caps.add(a.getString(j)))throw new IllegalStateException("模板功能重复");
            Template t=new Template(id,row.getString("name"),caps);
            if(!ids.add(t.id)||!names.add(TemplatePolicy.nameKey(t.name)))throw new IllegalStateException("模板记录重复");
            out.add(t);
        }
        return out;
    }
    void save(String id,String name,Collection<String> caps) throws Exception {
        List<Template> rows=read();String actual=id==null?UUID.randomUUID().toString():id;
        Template next=new Template(actual,name,caps);int index=-1;
        for(int i=0;i<rows.size();i++){
            Template t=rows.get(i);
            if(t.id.equals(actual))index=i;
            else if(TemplatePolicy.nameKey(t.name).equals(TemplatePolicy.nameKey(next.name)))throw new IllegalArgumentException("模板名称已存在");
        }
        if(id!=null&&index<0)throw new IllegalStateException("模板已不存在");
        if(index>=0)rows.set(index,next);
        else{if(rows.size()>=TemplatePolicy.MAX_TEMPLATES)throw new IllegalArgumentException("最多保存 40 个模板");rows.add(next);}
        write(rows);
    }
    void delete(String id) throws Exception {
        List<Template> rows=read();
        if(!rows.removeIf(t->t.id.equals(id)))throw new IllegalStateException("模板已不存在");
        write(rows);
    }
    Map<String,Set<String>> snapshot() throws Exception {return snapshot(read());}
    private static Map<String,Set<String>> snapshot(List<Template> rows){
        Map<String,Set<String>> result=new LinkedHashMap<>();
        for(Template t:rows)result.put(t.name,t.caps);
        return result;
    }
    int merge(Map<String,Set<String>> imported,TemplateBackupPolicy.Plan expected) throws Exception {
        List<Template> rows=read();
        TemplateBackupPolicy.Plan current=TemplateBackupPolicy.merge(snapshot(rows),imported);
        if(!current.sameAs(expected))throw new IllegalStateException("本机模板已变化，请重新预览");
        if(current.additions.isEmpty())return 0;
        for(Map.Entry<String,Set<String>> row:current.additions.entrySet())
            rows.add(new Template(UUID.randomUUID().toString(),row.getKey(),row.getValue()));
        write(rows);return current.additions.size();
    }
    private void write(List<Template> rows) throws Exception {
        JSONArray data=new JSONArray();
        for(Template t:rows){
            JSONObject row=new JSONObject();row.put("id",t.id);row.put("name",t.name);
            row.put("caps",new JSONArray(t.caps));data.put(row);
        }
        if(!prefs.edit().putString("templates",data.toString()).commit())throw new IllegalStateException("模板保存失败");
    }
}
