package com.sockc.unicomhook;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;

/** Manual, read-only release check. Never sends credentials or installs an APK. */
final class UpdateChecker {
    private static final int MAX_RESPONSE=512*1024;
    static final class Release {
        final String tag,version,notes,page;
        Release(String tag,String notes){
            this.tag=tag;this.version=UpdatePolicy.stableVersion(tag);
            this.notes=notes;this.page=UpdatePolicy.releasePage(tag);
        }
    }
    private UpdateChecker(){}
    static Release check() throws Exception {
        HttpsURLConnection connection=(HttpsURLConnection)new URL(UpdatePolicy.API).openConnection();
        try{
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(10000);connection.setReadTimeout(15000);
            connection.setRequestMethod("GET");connection.setUseCaches(false);
            connection.setRequestProperty("Accept","application/vnd.github+json");
            connection.setRequestProperty("User-Agent","S-Tool-UpdateCheck");
            int status=connection.getResponseCode();
            if(status==403||status==429)throw new IOException("GitHub 暂时限制请求，请稍后手动重试。");
            if(status==404)throw new IOException("无法访问正式版本信息，请通过发布页核对。");
            if(status!=200)throw new IOException("版本服务暂不可用（HTTP "+status+"）。");
            if(connection.getContentLength()>MAX_RESPONSE)throw new IOException("版本响应过大。");
            byte[] bytes;
            try(InputStream in=connection.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buffer=new byte[4096];int n;
                while((n=in.read(buffer))!=-1){
                    if(out.size()+n>MAX_RESPONSE)throw new IOException("版本响应过大。");
                    out.write(buffer,0,n);
                }
                bytes=out.toByteArray();
            }
            JSONObject json=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
            if(json.getBoolean("draft")||json.getBoolean("prerelease"))throw new IOException("未取得正式发布版本。");
            String tag=json.getString("tag_name");
            String page=UpdatePolicy.releasePage(tag);
            if(!page.equals(json.getString("html_url")))throw new IOException("发布地址校验失败。");
            JSONArray assets=json.getJSONArray("assets");boolean apk=false;
            for(int i=0;i<assets.length();i++){
                JSONObject item=assets.getJSONObject(i);
                if(UpdatePolicy.officialApk(tag,item.getString("name"),item.getString("browser_download_url"))&&
                        item.optLong("size",0)>0&&"uploaded".equals(item.optString("state")))apk=true;
            }
            if(!apk)throw new IOException("正式 APK 尚未就绪，请稍后检查。");
            String notes=json.isNull("body")?"":json.optString("body","");
            if(notes.length()>2500)notes=notes.substring(0,2500)+"…（完整说明见发布页）";
            return new Release(tag,notes.trim());
        }finally{connection.disconnect();}
    }
}
