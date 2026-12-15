package com.brandediab;
import org.apache.cordova.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import android.content.Context;

public class BrandedPlugin extends CordovaPlugin {
    static File pending(Context c) { return new File(c.getCacheDir(),"brandediab-pending.json"); }
    static String hash(String s) throws Exception {
        byte[] bytes=MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
        StringBuilder b=new StringBuilder(); for(byte x:bytes) b.append(String.format(java.util.Locale.ROOT,"%02x",x & 255)); return b.toString();
    }
    @Override public boolean execute(String action, JSONArray args, CallbackContext cb) {
        if ("reset".equals(action)) { pending(cordova.getActivity()).delete(); cb.success(); return true; }
        if (!"arm".equals(action)) return false;
        File tmp=null;
        try {
            JSONObject cfg=new JSONObject(args.getJSONObject(0).toString());
            cfg.put("urlHash",hash(cfg.getString("url"))); cfg.remove("url");
            cfg.put("expires",System.currentTimeMillis()+15000L);
            Context c=cordova.getActivity(); tmp=File.createTempFile("brandediab-",".tmp",c.getCacheDir());
            byte[] data=cfg.toString().getBytes(StandardCharsets.UTF_8);
            if(data.length>300000) throw new IOException("Config too large");
            try(FileOutputStream out=new FileOutputStream(tmp)){out.write(data);out.getFD().sync();}
            if(!tmp.renameTo(pending(c))) throw new IOException("Cannot publish config");
            cb.success();
        } catch(Exception e) { if(tmp!=null) tmp.delete(); cb.error("BRANDING_UNAVAILABLE"); }
        return true;
    }
}
