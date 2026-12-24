package org.local.llamachat;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    static { System.loadLibrary("llamachat"); }
    private static native long openModel(byte[] path);
    private static native void closeModel(long handle);
    private static native byte[] generate(long handle, byte[] prompt);
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private long model;
    private boolean busy, destroyed;
    private TextView transcript, status;
    private EditText input;
    private Button choose, send, reset;
    private final StringBuilder history = new StringBuilder();
    private File modelFile() { return new File(getFilesDir(), "model.gguf"); }
    private static byte[] utf8(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(20, 24, 20, 16);
        status = new TextView(this);
        root.addView(status);
        choose = new Button(this); choose.setText("Elegir modelo GGUF"); root.addView(choose);
        reset = new Button(this); reset.setText("Nuevo chat"); root.addView(reset);
        ScrollView scroll = new ScrollView(this);
        transcript = new TextView(this); transcript.setTextIsSelectable(true);
        scroll.addView(transcript);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        input = new EditText(this); input.setHint("Escribe tu mensaje"); input.setMaxLines(4); root.addView(input);
        send = new Button(this); send.setText("Enviar"); root.addView(send);
        setContentView(root);
        choose.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
            startActivityForResult(i, 1);
        });
        reset.setOnClickListener(v -> { history.setLength(0); transcript.setText(""); });
        send.setOnClickListener(v -> sendMessage());
        if (modelFile().isFile()) load(null);
        else update("Selecciona tu archivo GGUF para comenzar.");
    }
    private void update(String message) {
        if (destroyed) return;
        status.setText(message);
        choose.setEnabled(!busy); reset.setEnabled(!busy);
        send.setEnabled(!busy && model != 0);
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 1 && result == RESULT_OK && data != null && data.getData() != null) load(data.getData());
    }
    private void load(Uri uri) {
        busy = true; update(uri == null ? "Cargando modelo…" : "Copiando y cargando modelo…");
        worker.execute(() -> {
            try {
                if (uri != null) {
                    File temp = new File(getFilesDir(), "import.tmp");
                    try (InputStream in = getContentResolver().openInputStream(uri);
                         FileOutputStream out = new FileOutputStream(temp)) {
                        if (in == null) throw new IOException("No se pudo abrir el archivo");
                        byte[] header = new byte[4];
                        new DataInputStream(in).readFully(header);
                        if (header[0]!='G' || header[1]!='G' || header[2]!='U' || header[3]!='F')
                            throw new IOException("El archivo no es GGUF");
                        out.write(header);
                        byte[] buf = new byte[1024 * 1024]; int n;
                        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                    }
                    if (model != 0) { closeModel(model); model = 0; }
                    if (!temp.renameTo(modelFile())) throw new IOException("No se pudo guardar el modelo");
                }
                if (model == 0) model = openModel(utf8(modelFile().getAbsolutePath()));
                runOnUiThread(() -> {
                    busy = false;
                    if (uri != null) { history.setLength(0); transcript.setText(""); }
                    update("Modelo listo · sin conexión");
                });
            } catch (Exception e) {
                String msg = e.toString();
                runOnUiThread(() -> { busy = false; update(msg); });
            }
        });
    }
    private void sendMessage() {
        String message = input.getText().toString().trim();
        if (message.isEmpty() || busy || model == 0) return;
        input.setText(""); busy = true; update("Generando…");
        transcript.append("Tú: " + message + "\n\n");
        String turn = "<|start_header_id|>user<|end_header_id|>\n\n" + message + "<|eot_id|>";
        String prompt = "<|begin_of_text|>" + history + turn + "<|start_header_id|>assistant<|end_header_id|>\n\n";
        worker.execute(() -> {
            try {
                String answer = new String(generate(model, utf8(prompt)), StandardCharsets.UTF_8).trim();
                runOnUiThread(() -> {
                    if (destroyed) return;
                    history.append(turn).append("<|start_header_id|>assistant<|end_header_id|>\n\n")
                        .append(answer).append("<|eot_id|>");
                    transcript.append("IA: " + answer + "\n\n");
                    busy = false; update("Modelo listo · sin conexión");
                });
            } catch (Exception e) {
                String msg = e.toString();
                runOnUiThread(() -> { busy = false; update(msg); });
            }
        });
    }
    @Override protected void onDestroy() {
        destroyed = true;
        worker.execute(() -> { if (model != 0) { closeModel(model); model = 0; } });
        worker.shutdown();
        super.onDestroy();
    }
}
