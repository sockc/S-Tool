package com.sockc.unicomhook;
import java.util.*;
import java.nio.*;
import java.nio.charset.*;

/** Explicit boolean settings only. Strict schema, bounded input, no partial import. */
final class ConfigBackupPolicy {
    static final String HEADER="S-Tool-Config/1";
    static final int MAX_BYTES=262144,MAX_KEYS=4096,MAX_KEY_LENGTH=240;
    private static final Set<String> GLOBAL=new HashSet<>(FeatureRegistry.allPreferenceKeys());
    static boolean allowed(String key){
        if(key==null||key.length()>MAX_KEY_LENGTH||!key.matches("[A-Za-z0-9_.-]+"))return false;
        if(GLOBAL.contains(key))return true;
        for(String cap:FeatureRegistry.universalCapabilities()){
            String pkg=FeatureRegistry.packageFromUniversalAppKey(cap,key);
            if(pkg!=null&&AppConfigPolicy.validPackage(pkg)&&!Arrays.asList("android","com.android.systemui","com.android.settings","com.sockc.unicomhook").contains(pkg))return true;
        }
        return false;
    }
    static Map<String,Boolean> snapshot(Map<String,?> prefs){
        Map<String,Boolean> out=new TreeMap<>();
        for(String key:GLOBAL)out.put(key,HomeAppPolicy.enabled(prefs,key));
        for(Map.Entry<String,?> entry:prefs.entrySet())if(allowed(entry.getKey())&&entry.getValue() instanceof Boolean)out.put(entry.getKey(),(Boolean)entry.getValue());
        return out;
    }
    static byte[] encode(Map<String,Boolean> settings){
        validate(settings);
        StringBuilder out=new StringBuilder(HEADER).append('\n');
        for(Map.Entry<String,Boolean> e:new TreeMap<>(settings).entrySet())out.append(e.getKey()).append('=').append(e.getValue()?'1':'0').append('\n');
        byte[] bytes=out.toString().getBytes(StandardCharsets.UTF_8);
        if(bytes.length>MAX_BYTES)throw new IllegalArgumentException("备份文件过大");
        return bytes;
    }
    static Map<String,Boolean> decode(byte[] bytes){
        if(bytes==null||bytes.length==0||bytes.length>MAX_BYTES)throw new IllegalArgumentException("备份大小无效");
        final String text;
        try{text=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();}
        catch(CharacterCodingException e){throw new IllegalArgumentException("无效 UTF-8");}
        String[] lines=text.split("\\r?\\n",-1);
        if(lines.length<2||lines.length>MAX_KEYS+2||!HEADER.equals(lines[0]))throw new IllegalArgumentException("不支持的备份格式或版本");
        Map<String,Boolean> out=new LinkedHashMap<>();
        for(int i=1;i<lines.length;i++){
            String line=lines[i];if(i==lines.length-1&&line.isEmpty())continue;
            int eq=line.indexOf('=');
            if(eq<=0||eq!=line.length()-2)throw new IllegalArgumentException("无效配置行");
            String key=line.substring(0,eq),value=line.substring(eq+1);
            if(!allowed(key)||(!"0".equals(value)&&!"1".equals(value))||out.containsKey(key))throw new IllegalArgumentException("未知、重复或无效配置项");
            out.put(key,"1".equals(value));
        }
        validate(out);return Collections.unmodifiableMap(out);
    }
    private static void validate(Map<String,Boolean> settings){
        if(settings==null||settings.isEmpty()||settings.size()>MAX_KEYS)throw new IllegalArgumentException("配置数量无效");
        for(Map.Entry<String,Boolean> e:settings.entrySet())if(!allowed(e.getKey())||e.getValue()==null)throw new IllegalArgumentException("无效配置");
    }
    static Map<String,Boolean> changes(Map<String,?> current,Map<String,Boolean> imported){
        validate(imported);
        Map<String,Boolean> out=new TreeMap<>();
        for(Map.Entry<String,Boolean> e:imported.entrySet())if(HomeAppPolicy.enabled(current,e.getKey())!=e.getValue())out.put(e.getKey(),e.getValue());
        return out;
    }
    static int globalChanges(Map<String,Boolean> changes){int n=0;for(String key:changes.keySet())if(GLOBAL.contains(key))n++;return n;}
    static Set<String> affectedPackages(Map<String,Boolean> changes){
        Set<String> pkgs=new TreeSet<>();
        for(String key:changes.keySet())for(String cap:FeatureRegistry.universalCapabilities()){
            String pkg=FeatureRegistry.packageFromUniversalAppKey(cap,key);if(pkg!=null)pkgs.add(pkg);
        }
        return pkgs;
    }
}
