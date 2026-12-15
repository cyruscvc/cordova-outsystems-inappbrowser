package com.brandediab;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.util.Base64;
import android.view.*;
import android.widget.*;
import android.webkit.WebView;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.WeakHashMap;

public class BrowserInitializer extends ContentProvider implements Application.ActivityLifecycleCallbacks {
    private static final String PREFIX="com.outsystems.plugins.inappbrowser.osinappbrowserlib.views.";
    private final WeakHashMap<Activity,Session> sessions=new WeakHashMap<>();
    @Override public boolean onCreate(){
        Context c=getContext();
        if(c!=null && c.getApplicationContext() instanceof Application)
            ((Application)c.getApplicationContext()).registerActivityLifecycleCallbacks(this);
        return true;
    }
    @Override public void onActivityStarted(Activity a){
        String name=a.getClass().getName();
        if(!name.equals(PREFIX+"OSIABWebViewActivity") && !name.equals(PREFIX+"OSIABWebViewActivitySharing")) return;
        if(sessions.containsKey(a)) return;
        File pending=BrandedPlugin.pending(a);
        try {
            String url=a.getIntent().getStringExtra("WEB_VIEW_URL_EXTRA");
            if(url==null || !pending.isFile()) return;
            JSONObject cfg=read(pending);
            if(cfg.optLong("expires")<System.currentTimeMillis()){pending.delete();return;}
            if(!BrandedPlugin.hash(url).equals(cfg.optString("urlHash"))) return;
            File claim=new File(a.getCacheDir(),"brandediab-claim-"+java.util.UUID.randomUUID()+".json");
            if(!pending.renameTo(claim)) return;
            try {cfg=read(claim);} finally {claim.delete();}
            if(cfg.optLong("expires")<System.currentTimeMillis() || !BrandedPlugin.hash(url).equals(cfg.optString("urlHash"))) return;
            View toolbar=find(a,"toolbar"), close=find(a,"close_button"), web=find(a,"webview");
            if(toolbar==null || close==null || !(web instanceof WebView) || !(toolbar.getParent() instanceof LinearLayout) || !close.hasOnClickListeners() || toolbar.getVisibility()!=View.VISIBLE) return;
            Session s=new Session(a,(LinearLayout)toolbar.getParent(),toolbar,close,(WebView)web,cfg);
            sessions.put(a,s); s.tick.run();
        }catch(Exception ignored){ /* fail open: retain official toolbar */ }
    }
    private static JSONObject read(File f) throws Exception {
        if(f.length()>300000) throw new IOException("Config too large");
        try(InputStream in=new FileInputStream(f); ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){out.write(b,0,n);if(out.size()>300000)throw new IOException();}
            return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
        }
    }
    private static View find(Activity a,String name){int id=a.getResources().getIdentifier(name,"id",a.getPackageName());return id==0?null:a.findViewById(id);}
    private static int dp(Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    private static String origin(String url){
        if(url==null)return "";
        Uri u=Uri.parse(url); String h=u.getHost(); if(!"https".equalsIgnoreCase(u.getScheme())||h==null||u.getUserInfo()!=null)return "";
        return "https://"+h.toLowerCase(java.util.Locale.ROOT)+(u.getPort()==-1||u.getPort()==443?"":":"+u.getPort());
    }
    private static Bitmap icon(String value){
        try{if(value.isEmpty()||value.length()>131072)return null;byte[] raw=Base64.decode(value,Base64.DEFAULT);
            BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(raw,0,raw.length,opt);
            if(opt.outWidth<1||opt.outHeight<1||opt.outWidth>1024||opt.outHeight>1024)return null;
            opt.inJustDecodeBounds=false;return BitmapFactory.decodeByteArray(raw,0,raw.length,opt);
        }catch(Exception e){return null;}
    }
    private static class Session {
        final Activity a;final LinearLayout parent;final View toolbar,close;final WebView web;final JSONObject cfg;
        final Handler handler=new Handler(Looper.getMainLooper()); LinearLayout header; boolean stopped=false;
        final Runnable tick=new Runnable(){public void run(){
            if(stopped||a.isFinishing()||a.isDestroyed()){restore();return;}
            try{if(cfg.optString("origin").equals(origin(web.getUrl()))){show();}else restore();}catch(Exception e){restore();stopped=true;}
            if(!stopped)handler.postDelayed(this,200);
        }};
        Session(Activity a,LinearLayout p,View t,View c,WebView w,JSONObject config){this.a=a;parent=p;toolbar=t;close=c;web=w;cfg=config;}
        void show() throws Exception {
            if(header!=null)return;
            int i=parent.indexOfChild(toolbar); if(i<0)return;
            LinearLayout row=new LinearLayout(a);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(a,16),0,dp(a,12),0);
            row.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{Color.parseColor(cfg.getString("start")),Color.parseColor(cfg.getString("end"))}));
            int fg=Color.parseColor(cfg.getString("text"));
            Bitmap logo=icon(cfg.optString("icon"));
            if(logo!=null){ImageView v=new ImageView(a);v.setImageBitmap(logo);v.setScaleType(ImageView.ScaleType.FIT_CENTER);row.addView(v,new LinearLayout.LayoutParams(dp(a,36),dp(a,36)));}
            LinearLayout labels=new LinearLayout(a);labels.setOrientation(LinearLayout.VERTICAL);labels.setPadding(logo==null?0:dp(a,10),0,dp(a,8),0);
            TextView title=new TextView(a);title.setText(cfg.optString("title"));title.setTextColor(fg);title.setTextSize(18);title.setTypeface(null,Typeface.BOLD);title.setSingleLine();title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView host=new TextView(a);host.setText(cfg.optString("origin"));host.setTextColor(fg);host.setTextSize(11);host.setSingleLine();host.setEllipsize(android.text.TextUtils.TruncateAt.END);
            labels.addView(title);labels.addView(host);row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
            ImageButton exit=new ImageButton(a);Bitmap exitImage=icon(cfg.optString("closeIcon"));if(exitImage!=null)exit.setImageBitmap(exitImage);else exit.setImageDrawable(a.getApplicationInfo().loadIcon(a.getPackageManager()));
            exit.setScaleType(ImageView.ScaleType.FIT_CENTER);exit.setPadding(dp(a,6),dp(a,6),dp(a,6),dp(a,6));exit.setBackgroundColor(Color.TRANSPARENT);exit.setContentDescription("Return to host app");
            exit.setOnClickListener(v->{if(!close.performClick())restore();});row.addView(exit,new LinearLayout.LayoutParams(dp(a,48),dp(a,48)));
            // Only hide the official toolbar after the replacement and close action exist.
            parent.addView(row,i,new LinearLayout.LayoutParams(-1,dp(a,56)));header=row;toolbar.setVisibility(View.GONE);
        }
        void restore(){if(header!=null){toolbar.setVisibility(View.VISIBLE);parent.removeView(header);header=null;}}
        void stop(){stopped=true;handler.removeCallbacks(tick);restore();}
    }
    @Override public void onActivityDestroyed(Activity a){Session s=sessions.remove(a);if(s!=null)s.stop();}
    @Override public void onActivityCreated(Activity a,Bundle b){}
    @Override public void onActivityResumed(Activity a){}
    @Override public void onActivityPaused(Activity a){}
    @Override public void onActivityStopped(Activity a){}
    @Override public void onActivitySaveInstanceState(Activity a,Bundle b){}
    @Override public Cursor query(Uri u,String[] p,String s,String[] args,String sort){return null;}
    @Override public String getType(Uri u){return null;}
    @Override public Uri insert(Uri u,ContentValues v){return null;}
    @Override public int delete(Uri u,String s,String[] args){return 0;}
    @Override public int update(Uri u,ContentValues v,String s,String[] args){return 0;}
}
