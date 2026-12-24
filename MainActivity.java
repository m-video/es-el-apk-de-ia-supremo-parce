package org.local.llamachat;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    static { System.loadLibrary("llamachat"); }
    private static native long openModel(byte[] path);
    private static native void closeModel(long handle);
    private static native byte[] generate(long handle, byte[] prompt);
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final StringBuilder history = new StringBuilder();
    private long model;
    private boolean busy, destroyed;
    private LinearLayout messages;
    private ScrollView scroll;
    private TextView status, send, reset;
    private EditText input;
    private final int bg=0xff10111c, panel=0xff1c1e30, ink=0xfff1efff, muted=0xffaaa9c4, accent=0xffa594ff;
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    private GradientDrawable shape(int a, int b, int radius) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{a,b});
        d.setCornerRadius(dp(radius)); return d;
    }
    private TextView label(String text, int size, int color, boolean bold) {
        TextView t=new TextView(this); t.setText(text); t.setTextSize(size); t.setTextColor(color);
        if(bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return t;
    }
    private void pad(View v, int l,int t,int r,int b) { v.setPadding(dp(l),dp(t),dp(r),dp(b)); }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(bg); getWindow().setNavigationBarColor(bg);
        LinearLayout root=new LinearLayout(this); root.setOrientation(1); root.setBackgroundColor(bg);
        pad(root,16,12,16,12);
        LinearLayout header=new LinearLayout(this); header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackground(shape(0xff352666,0xff202642,24)); pad(header,16,14,14,14);
        TextView mark=label("✦",30,0xffffffff,true); mark.setGravity(Gravity.CENTER);
        mark.setBackground(shape(0xff8756ee,0xff5769e8,16));
        header.addView(mark,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout titles=new LinearLayout(this); titles.setOrientation(1); pad(titles,12,0,0,0);
        titles.addView(label("Llama Studio",22,ink,true));
        status=label("●  Iniciando modelo",12,muted,false); titles.addView(status);
        header.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
        reset=label("＋",25,ink,false); reset.setGravity(Gravity.CENTER);
        reset.setContentDescription("Nuevo chat"); reset.setBackground(shape(0xff453875,0xff343451,14));
        header.addView(reset,new LinearLayout.LayoutParams(dp(42),dp(42)));
        root.addView(header,new LinearLayout.LayoutParams(-1,-2));
        scroll=new ScrollView(this); scroll.setFillViewport(true);
        messages=new LinearLayout(this); messages.setOrientation(1); pad(messages,0,16,0,12);
        scroll.addView(messages); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        welcome();
        LinearLayout composer=new LinearLayout(this); composer.setGravity(Gravity.BOTTOM);
        composer.setBackground(shape(panel,0xff25243b,22)); pad(composer,10,8,8,8);
        input=new EditText(this); input.setTextColor(ink); input.setHintTextColor(muted);
        input.setHint("Escribe a Llama…"); input.setTextSize(16); input.setBackgroundColor(Color.TRANSPARENT);
        input.setMaxLines(5); pad(input,8,10,8,10);
        composer.addView(input,new LinearLayout.LayoutParams(0,-2,1));
        send=label("➜",22,0xffffffff,true); send.setGravity(Gravity.CENTER);
        send.setContentDescription("Enviar"); send.setBackground(shape(0xff9058f2,0xff5268df,16));
        composer.addView(send,new LinearLayout.LayoutParams(dp(44),dp(44)));
        root.addView(composer,new LinearLayout.LayoutParams(-1,-2));
        TextView foot=label("PRIVADO  ·  IA LOCAL",10,muted,true); foot.setGravity(Gravity.CENTER);
        pad(foot,0,9,0,0); root.addView(foot);
        setContentView(root);
        reset.setOnClickListener(v->{if(!busy){history.setLength(0); welcome();}});
        send.setOnClickListener(v->sendMessage());
        load();
    }
    private void welcome() {
        messages.removeAllViews();
        TextView title=label("Tu asistente personal",24,ink,true); pad(title,6,14,6,4); messages.addView(title);
        TextView sub=label("Pregunta, aprende y crea con Llama desde tu dispositivo.",15,muted,false);
        pad(sub,6,0,6,20); messages.addView(sub);
        for(String q:new String[]{"Explícame cómo funciona la IA", "Ayúdame a estudiar matemáticas", "Dame ideas para una historia"}) {
            TextView chip=label("✧   "+q,15,ink,false); chip.setBackground(shape(panel,0xff24253b,16));
            pad(chip,14,14,14,14); LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
            p.bottomMargin=dp(8); messages.addView(chip,p);
            chip.setOnClickListener(v->{if(!busy && model!=0){input.setText(q); input.setSelection(q.length());}});
        }
    }
    private void bubble(String who,String text,boolean user) {
        LinearLayout box=new LinearLayout(this); box.setOrientation(1);
        box.setBackground(shape(user?0xff34285b:panel,user?0xff28234a:0xff22243a,18));
        pad(box,14,10,14,12);
        box.addView(label(who,12,user?accent:0xffb6a8ff,true));
        TextView body=label(text,16,ink,false); body.setTextIsSelectable(true); pad(body,0,5,0,0); box.addView(body);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.leftMargin=dp(user?28:0); p.rightMargin=dp(user?0:16); p.bottomMargin=dp(10);
        messages.addView(box,p); scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
    }
    private void state(String s) {
        if(destroyed)return;
        status.setText("●  "+s); send.setAlpha(!busy && model!=0?1f:0.45f);
        reset.setAlpha(busy?0.5f:1f);
    }
    private void load() {
        busy=true; state("Preparando modelo…");
        worker.execute(()->{
            try {
                File file=new File(getFilesDir(),"model.gguf");
                if(!file.isFile()) {
                    File temp=new File(getFilesDir(),"model.tmp");
                    try(InputStream in=getAssets().open("model.gguf"); FileOutputStream out=new FileOutputStream(temp)) {
                        byte[] b=new byte[1024*1024]; int n;
                        while((n=in.read(b))!=-1)out.write(b,0,n);
                    }
                    if(!temp.renameTo(file))throw new IOException("No se pudo guardar el modelo");
                }
                model=openModel(bytes(file.getAbsolutePath()));
                runOnUiThread(()->{busy=false; state("Modelo listo · Sin conexión");});
            } catch(Exception e) {
                String err=e.toString(); runOnUiThread(()->{busy=false; state("Error al cargar"); bubble("Sistema",err,false);});
            }
        });
    }
    private void sendMessage() {
        String q=input.getText().toString().trim();
        if(q.isEmpty() || busy || model==0)return;
        input.setText(""); busy=true; state("Pensando…");
        ((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(),0);
        if(messages.getChildCount()>0 && messages.getChildAt(0) instanceof TextView)messages.removeAllViews();
        bubble("Tú",q,true);
        String turn="<|start_header_id|>user<|end_header_id|>\n\n"+q+"<|eot_id|>";
        String prompt="<|begin_of_text|>"+history+turn+"<|start_header_id|>assistant<|end_header_id|>\n\n";
        worker.execute(()->{
            try {
                String answer=new String(generate(model,bytes(prompt)),StandardCharsets.UTF_8).trim();
                runOnUiThread(()->{
                    if(destroyed)return;
                    history.append(turn).append("<|start_header_id|>assistant<|end_header_id|>\n\n")
                        .append(answer).append("<|eot_id|>");
                    bubble("✦  Llama",answer,false); busy=false; state("Modelo listo · Sin conexión");
                });
            } catch(Exception e) {
                String err=e.toString(); runOnUiThread(()->{busy=false; state("Modelo listo"); bubble("Sistema",err,false);});
            }
        });
    }
    @Override protected void onDestroy() {
        destroyed=true; worker.execute(()->{if(model!=0){closeModel(model); model=0;}});
        worker.shutdown(); super.onDestroy();
    }
}

