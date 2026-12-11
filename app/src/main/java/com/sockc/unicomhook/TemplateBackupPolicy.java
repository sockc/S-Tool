package com.sockc.unicomhook;

import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.util.*;

/** Portable template-only format; no package names, IDs, device data or Hook preferences. */
final class TemplateBackupPolicy {
    static final String HEADER="S-Tool-Templates/1";
    static final int MAX_BYTES=65536;
    private TemplateBackupPolicy(){}
    private static Map<String,Set<String>> validated(Map<String,? extends Collection<String>> rows){
        if(rows==null||rows.size()>TemplatePolicy.MAX_TEMPLATES)throw new IllegalArgumentException("模板数量无效");
        Map<String,Set<String>> result=new LinkedHashMap<>();Set<String> names=new HashSet<>();
        for(Map.Entry<String,? extends Collection<String>> row:rows.entrySet()){
            String name=TemplatePolicy.name(row.getKey());
            if(!name.equals(row.getKey())||!names.add(name.toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException("模板名称重复或无效");
            result.put(name,Collections.unmodifiableSet(TemplatePolicy.validate(row.getValue())));
        }
        return Collections.unmodifiableMap(result);
    }
    static byte[] encode(Map<String,? extends Collection<String>> rows){
        StringBuilder out=new StringBuilder(HEADER).append('\n');
        for(Map.Entry<String,Set<String>> row:validated(rows).entrySet())
            out.append(row.getKey()).append('\t').append(String.join(",",new TreeSet<>(row.getValue()))).append('\n');
        byte[] bytes=out.toString().getBytes(StandardCharsets.UTF_8);
        if(bytes.length>MAX_BYTES)throw new IllegalArgumentException("模板文件过大");
        return bytes;
    }
    static Map<String,Set<String>> decode(byte[] bytes){
        if(bytes==null||bytes.length==0||bytes.length>MAX_BYTES)throw new IllegalArgumentException("模板文件大小无效");
        final String input;
        try{input=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();}
        catch(CharacterCodingException e){throw new IllegalArgumentException("无效 UTF-8");}
        String[] lines=input.split("\\r?\\n",-1);
        if(lines.length<2||lines.length>TemplatePolicy.MAX_TEMPLATES+2||!HEADER.equals(lines[0]))
            throw new IllegalArgumentException("不支持的模板格式或版本（功能配置备份请使用原恢复入口）");
        Map<String,Set<String>> rows=new LinkedHashMap<>();
        for(int i=1;i<lines.length;i++){
            if(i==lines.length-1&&lines[i].isEmpty())continue;
            String[] parts=lines[i].split("\\t",-1);
            if(parts.length!=2||rows.containsKey(parts[0]))throw new IllegalArgumentException("模板记录无效或重复");
            String[] caps=parts[1].split(",",-1);
            Set<String> unique=new LinkedHashSet<>(Arrays.asList(caps));
            if(unique.size()!=caps.length)throw new IllegalArgumentException("模板功能重复");
            rows.put(parts[0],unique);
        }
        return validated(rows);
    }
    static final class Plan {
        final Map<String,Set<String>> additions;
        final Set<String> identical,conflicts;
        Plan(Map<String,Set<String>> additions,Set<String> identical,Set<String> conflicts){
            this.additions=Collections.unmodifiableMap(additions);
            this.identical=Collections.unmodifiableSet(identical);
            this.conflicts=Collections.unmodifiableSet(conflicts);
        }
        boolean sameAs(Plan p){
            return p!=null&&additions.equals(p.additions)&&identical.equals(p.identical)&&conflicts.equals(p.conflicts);
        }
    }
    static Plan merge(Map<String,? extends Collection<String>> local,Map<String,? extends Collection<String>> imported){
        Map<String,Set<String>> current=validated(local),incoming=validated(imported);
        Map<String,Set<String>> index=new HashMap<>();
        for(Map.Entry<String,Set<String>> row:current.entrySet())index.put(row.getKey().toLowerCase(Locale.ROOT),row.getValue());
        Map<String,Set<String>> add=new LinkedHashMap<>();Set<String> same=new LinkedHashSet<>(),conflicts=new LinkedHashSet<>();
        for(Map.Entry<String,Set<String>> row:incoming.entrySet()){
            Set<String> old=index.get(row.getKey().toLowerCase(Locale.ROOT));
            if(old==null)add.put(row.getKey(),row.getValue());
            else if(old.equals(row.getValue()))same.add(row.getKey());
            else conflicts.add(row.getKey());
        }
        if(current.size()+add.size()>TemplatePolicy.MAX_TEMPLATES)throw new IllegalArgumentException("导入后超过 40 个模板，请先整理本机模板");
        return new Plan(add,same,conflicts);
    }
}
