package com.campochat;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private final int green = Color.rgb(22, 132, 91);
    private LinearLayout root;

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.rgb(13, 94, 66));
        getWindow().setNavigationBarColor(Color.WHITE);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        showHome();
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        return t;
    }

    private void base(String subtitle) {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 28, 24, 20);
        root.setBackgroundColor(Color.rgb(247, 249, 247));
        setContentView(root);
        root.addView(text("CampoChat", 28, green, true));
        TextView sub = text(subtitle, 14, Color.DKGRAY, false);
        sub.setPadding(0, 4, 0, 22); root.addView(sub);
    }

    private void button(String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label); b.setAllCaps(false);
        b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, 7, 0, 7); root.addView(b, p);
    }

    private void showHome() {
        base("Mensajería cercana, sin depender de internet");
        TextView status = text("●  Sin dispositivo conectado", 15, Color.rgb(174, 104, 24), true);
        status.setPadding(0, 8, 0, 20); root.addView(status);
        root.addView(text("Tus conversaciones", 20, Color.BLACK, true));
        TextView empty = text("Todavía no hay conversaciones.\nConecta otro teléfono cercano para comenzar.", 15, Color.DKGRAY, false);
        empty.setPadding(0, 16, 0, 24); root.addView(empty);
        button("Buscar dispositivos cercanos", this::showConnect);
        button("Crear grupo", () -> showInfo("Grupos", "La creación de grupos estará disponible cuando esté lista la conexión entre teléfonos."));
        button("Stickers y emojis", () -> showInfo("Stickers", "La colección de stickers se agregará a la primera versión de mensajería."));
        TextView note = text("Versión inicial de desarrollo · 0.1.0", 12, Color.GRAY, false);
        note.setGravity(Gravity.CENTER); note.setPadding(0, 28, 0, 0); root.addView(note);
    }

    private void showConnect() {
        base("Conexión entre teléfonos");
        root.addView(text("Conexión local", 21, Color.BLACK, true));
        TextView info = text("Esta versión es la base visual de CampoChat. La búsqueda y el envío real de mensajes por Bluetooth y Wi-Fi Direct todavía deben implementarse y probarse en teléfonos físicos.", 15, Color.DKGRAY, false);
        info.setPadding(0, 14, 0, 20); root.addView(info);
        button("Volver", this::showHome);
    }

    private void showInfo(String title, String message) {
        base(title);
        TextView info = text(message, 16, Color.DKGRAY, false);
        info.setPadding(0, 12, 0, 24); root.addView(info);
        button("Volver al inicio", this::showHome);
    }
}
