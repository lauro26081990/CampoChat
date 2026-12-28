package com.campochat;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothServerSocket;
import android.bluetooth.BluetoothSocket;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.graphics.Color;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.UUID;

public class MainActivity extends Activity {
    private static final UUID APP_UUID = UUID.fromString("8d7a4b20-6c31-4a3f-9e12-1c5a7b9d2040");
    private final int green = Color.rgb(22, 132, 91);
    private LinearLayout root, messages;
    private BluetoothAdapter adapter;
    private BluetoothSocket socket;
    private OutputStream output;
    private Thread serverThread, readThread;
    private boolean receiverRegistered = false;
    private TextView status;
    private boolean isHomeScreen = true;
    private final java.util.ArrayList<BluetoothDevice> found = new java.util.ArrayList<>();

    private final BroadcastReceiver discoveryReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (BluetoothDevice.ACTION_FOUND.equals(intent.getAction())) {
                BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (device != null && !found.contains(device)) {
                    found.add(device);
                    String name = "Teléfono cercano";
                    try { if (device.getName() != null) name = device.getName(); } catch (SecurityException ignored) {}
                    addDeviceButton(name, device);
                }
            } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(intent.getAction())) {
                setStatus("Búsqueda terminada. Puedes volver a buscar.");
            }
        }
    };

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.rgb(13, 94, 66));
        getWindow().setNavigationBarColor(Color.WHITE);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        adapter = BluetoothAdapter.getDefaultAdapter();
        showHome();
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        return t;
    }

    private void base(String subtitle, boolean showBack) {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(16, 16, 16, 14);
        root.setBackgroundColor(Color.rgb(239, 234, 226));
        setContentView(root);
        TextView brand = text("CampoChat", 25, Color.WHITE, true);
        brand.setBackgroundColor(Color.rgb(7, 94, 84));
        brand.setPadding(16, 14, 16, 14);
        root.addView(brand);
        TextView sub = text(subtitle, 14, Color.rgb(65, 75, 70), false);
        sub.setPadding(4, 12, 4, 12); root.addView(sub);
        isHomeScreen = !showBack;
        if (showBack) button("← Regresar", this::showHome);
    }

    private void button(String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label); b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(18, 140, 126)));
        b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, 6, 0, 6); root.addView(b, p);
    }

    private void showHome() {
        base("Mensajes", false);
        TextView heading = text("Chats", 22, Color.rgb(30, 40, 36), true);
        heading.setPadding(2, 8, 2, 12);
        root.addView(heading);

        LinearLayout chatArea = new LinearLayout(this);
        chatArea.setOrientation(LinearLayout.VERTICAL);
        chatArea.setGravity(android.view.Gravity.CENTER);
        chatArea.setPadding(22, 30, 22, 30);
        chatArea.setBackgroundColor(Color.WHITE);
        LinearLayout.LayoutParams areaParams = new LinearLayout.LayoutParams(-1, 0, 1);
        areaParams.setMargins(0, 4, 0, 12);
        root.addView(chatArea, areaParams);

        TextView chatIcon = text("●", 38, Color.rgb(18, 140, 126), true);
        chatArea.addView(chatIcon);
        TextView emptyTitle = text("Tus conversaciones", 19, Color.rgb(35, 45, 40), true);
        emptyTitle.setPadding(0, 12, 0, 6);
        chatArea.addView(emptyTitle);
        TextView empty = text("Cuando te conectes con otro teléfono, tus chats aparecerán aquí.", 14, Color.DKGRAY, false);
        empty.setGravity(android.view.Gravity.CENTER);
        chatArea.addView(empty);

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(Color.WHITE);
        root.addView(nav, new LinearLayout.LayoutParams(-1, -2));
        navItem(nav, "Chats", this::showHome);
        navItem(nav, "Grupos", this::showGroups);
        navItem(nav, "Configuración", this::showSettings);
    }

    private void navItem(LinearLayout bar, String label, Runnable action) {
        Button item = new Button(this);
        item.setText(label);
        item.setAllCaps(false);
        item.setTextSize(12);
        item.setTextColor(Color.rgb(7, 94, 84));
        item.setBackgroundColor(Color.TRANSPARENT);
        item.setOnClickListener(v -> action.run());
        bar.addView(item, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private void showGroups() {
        base("Grupos", true);
        root.addView(text("Tus grupos", 20, Color.BLACK, true));
        TextView info = text("Aquí aparecerán tus conversaciones grupales. La creación y mensajería grupal se habilitarán en una siguiente etapa.", 15, Color.DKGRAY, false);
        info.setPadding(0, 14, 0, 18);
        root.addView(info);
        button("Crear grupo", () -> toast("La función de grupos todavía está en desarrollo."));
        button("Volver a chats", this::showHome);
    }

    private void showSettings() {
        base("Configuración", true);
        root.addView(text("Conexión", 20, Color.BLACK, true));
        root.addView(text("Estado: " + (socket != null && socket.isConnected() ? "Teléfono conectado" : "Sin teléfono conectado"), 15, socket != null && socket.isConnected() ? green : Color.rgb(174,104,24), true));
        button("Conectar con otro teléfono", this::beginConnection);
        button("Esperar que otro teléfono se conecte", this::startServer);
        button("Abrir conversación", () -> { if (socket != null && socket.isConnected()) showChat(); else toast("Primero conecta otro teléfono."); });
        root.addView(text("Bluetooth: " + (adapter != null && adapter.isEnabled() ? "Activado" : "Desactivado"), 15, Color.DKGRAY, false));
        button("Activar Bluetooth", () -> {
            if (adapter == null) { toast("Este teléfono no tiene Bluetooth."); return; }
            if (!hasPermissions()) { requestNeededPermissions(); return; }
            try {
                if (!adapter.isEnabled()) startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), 42);
                else toast("Bluetooth ya está activado.");
            } catch (SecurityException e) { toast("Permiso Bluetooth necesario."); }
        });
        root.addView(text("CampoChat funciona actualmente mediante conexión Bluetooth cercana. Wi-Fi Direct e internet todavía no están habilitados.", 13, Color.GRAY, false));
        root.addView(text("Apariencia", 20, Color.BLACK, true));
        root.addView(text("Diseño verde inspirado en WhatsApp", 15, Color.DKGRAY, false));
        button("Volver a chats", this::showHome);
    }

    private boolean hasPermissions() {
        if (Build.VERSION.SDK_INT >= 31) {
            return checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED;
        }
        return Build.VERSION.SDK_INT < 23 || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestNeededPermissions() {
        if (Build.VERSION.SDK_INT >= 31) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE}, 41);
        } else if (Build.VERSION.SDK_INT >= 23) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 41);
        }
    }

    private void beginConnection() {
        if (adapter == null) { toast("Este teléfono no tiene Bluetooth."); return; }
        if (!hasPermissions()) { requestNeededPermissions(); return; }
        try {
            if (!adapter.isEnabled()) {
                startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), 42);
                return;
            }
            showDevices();
            if (!receiverRegistered) {
                IntentFilter f = new IntentFilter(BluetoothDevice.ACTION_FOUND);
                f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
                if (Build.VERSION.SDK_INT >= 33) registerReceiver(discoveryReceiver, f, Context.RECEIVER_EXPORTED);
                else registerReceiver(discoveryReceiver, f);
                receiverRegistered = true;
            }
            found.clear();
            setStatus("Revisando teléfonos vinculados y buscando cercanos…");
            try {
                for (BluetoothDevice paired : adapter.getBondedDevices()) {
                    if (paired != null && !found.contains(paired)) {
                        found.add(paired);
                        String pairedName = "Teléfono vinculado";
                        try { if (paired.getName() != null) pairedName = paired.getName(); } catch (SecurityException ignored) {}
                        addDeviceButton(pairedName + " (vinculado)", paired);
                    }
                }
            } catch (SecurityException ignored) {}
            boolean started = adapter.startDiscovery();
            if (started) setStatus("Buscando teléfonos cercanos. Mantén abierta esta pantalla…");
            else setStatus("Android no inició la búsqueda. Apaga y enciende Bluetooth e inténtalo otra vez.");
        } catch (SecurityException e) { toast("Permite los permisos de dispositivos cercanos."); }
    }

    private void showDevices() {
        base("Teléfonos Bluetooth cercanos", true);
        status = text("Preparando búsqueda…", 14, Color.DKGRAY, false);
        root.addView(status);
        button("Volver a buscar", this::beginConnection);
        button("Esperar conexión entrante", this::startServer);
        root.addView(text("Dispositivos encontrados", 18, Color.BLACK, true));
    }

    private void setStatus(String value) {
        runOnUiThread(() -> { if (status != null) status.setText(value); });
    }

    private void addDeviceButton(String name, BluetoothDevice device) {
        runOnUiThread(() -> {
            Button b = new Button(this);
            b.setAllCaps(false);
            b.setText(name + " · Conectar");
            b.setOnClickListener(v -> connectTo(device));
            root.addView(b);
        });
    }

    private void startServer() {
        if (adapter == null) { toast("Bluetooth no disponible."); return; }
        if (!hasPermissions()) { requestNeededPermissions(); return; }
        try {
            if (!adapter.isEnabled()) {
                startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), 42);
                return;
            }
            showDevices();
            Intent discoverable = new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
            discoverable.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300);
            startActivityForResult(discoverable, 43);
            setStatus("Esperando que otro teléfono se conecte…");
            serverThread = new Thread(() -> {
                try (BluetoothServerSocket server = adapter.listenUsingRfcommWithServiceRecord("CampoChat", APP_UUID)) {
                    BluetoothSocket incoming = server.accept();
                    onConnected(incoming);
                } catch (IOException | SecurityException e) {
                    setStatus("No se pudo iniciar la espera. Intenta otra vez.");
                }
            });
            serverThread.start();
        } catch (SecurityException e) { toast("No se pudo activar la conexión Bluetooth."); }
    }

    private void connectTo(BluetoothDevice device) {
        if (!hasPermissions()) { requestNeededPermissions(); return; }
        try {
            if (adapter.isDiscovering()) adapter.cancelDiscovery();
            setStatus("Conectando…");
            new Thread(() -> {
                try {
                    BluetoothSocket s = device.createRfcommSocketToServiceRecord(APP_UUID);
                    s.connect();
                    onConnected(s);
                } catch (IOException | SecurityException e) {
                    setStatus("No se pudo conectar. En el otro teléfono pulsa «Esperar conexión».");
                }
            }).start();
        } catch (SecurityException e) { toast("Permiso Bluetooth necesario."); }
    }

    private void onConnected(BluetoothSocket s) {
        try {
            socket = s;
            output = s.getOutputStream();
            runOnUiThread(() -> { toast("¡Teléfono conectado!"); showChat(); });
            readThread = new Thread(() -> {
                try {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
                    String line;
                    while ((line = reader.readLine()) != null) {
                        final String message = line;
                        runOnUiThread(() -> addMessage("Otro teléfono: " + message));
                    }
                } catch (IOException e) {
                    runOnUiThread(() -> toast("La conexión se cerró."));
                }
            });
            readThread.start();
        } catch (IOException e) { setStatus("Conexión interrumpida."); }
    }

    private void showChat() {
        base("Conversación Bluetooth", true);
        ScrollView scroll = new ScrollView(this);
        messages = new LinearLayout(this);
        messages.setOrientation(LinearLayout.VERTICAL);
        messages.setPadding(8, 8, 8, 8);
        messages.setBackgroundColor(Color.rgb(239, 234, 226));
        scroll.setBackgroundColor(Color.rgb(239, 234, 226));
        scroll.addView(messages);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout composer = new LinearLayout(this);
        composer.setOrientation(LinearLayout.HORIZONTAL);
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("Escribe un mensaje…");
        composer.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        Button send = new Button(this);
        send.setText("Enviar"); send.setAllCaps(false);
        send.setTextColor(Color.WHITE);
        send.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(18, 140, 126)));
        composer.addView(send);
        root.addView(composer);
        send.setOnClickListener(v -> {
            String value = input.getText().toString().trim();
            if (value.isEmpty()) return;
            try {
                if (output == null || socket == null || !socket.isConnected()) { toast("No hay conexión activa."); return; }
                output.write((value + "\n").getBytes("UTF-8"));
                output.flush();
                addMessage("Tú: " + value);
                input.setText("");
            } catch (IOException e) { toast("No se pudo enviar el mensaje."); }
        });
    }

    private void addMessage(String value) {
        if (messages == null) return;
        TextView bubble = text(value, 15, Color.BLACK, false);
        boolean mine = value.startsWith("Tú:");
        bubble.setBackgroundColor(mine ? Color.rgb(220, 248, 198) : Color.WHITE);
        bubble.setPadding(14, 10, 14, 10);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, 5, 0, 5);
        messages.addView(bubble, p);
    }

    private void toast(String value) { Toast.makeText(this, value, Toast.LENGTH_LONG).show(); }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 41) {
            boolean granted = grantResults.length > 0;
            for (int result : grantResults) granted &= result == PackageManager.PERMISSION_GRANTED;
            if (granted) beginConnection(); else toast("Se necesitan permisos para buscar teléfonos cercanos.");
        }
    }

    @Override public void onBackPressed() {
        if (!isHomeScreen) showHome();
        else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        try { if (adapter != null && adapter.isDiscovering() && hasPermissions()) adapter.cancelDiscovery(); } catch (Exception ignored) {}
        try { if (receiverRegistered) unregisterReceiver(discoveryReceiver); } catch (Exception ignored) {}
        try { if (socket != null) socket.close(); } catch (IOException ignored) {}
    }
}
