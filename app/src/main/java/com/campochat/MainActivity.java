package com.campochat;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.SharedPreferences;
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
import android.widget.ImageView;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.content.ContentResolver;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Base64;
import android.net.wifi.p2p.WifiP2pManager;
import android.net.wifi.p2p.WifiP2pDevice;
import android.net.wifi.p2p.WifiP2pConfig;
import android.net.wifi.p2p.WifiP2pInfo;
import android.net.wifi.p2p.WifiP2pDeviceList;
import android.net.wifi.p2p.WifiP2pGroup;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.UUID;

public class MainActivity extends Activity {
    private static final UUID APP_UUID = UUID.fromString("8d7a4b20-6c31-4a3f-9e12-1c5a7b9d2040");
    private final int blue = Color.rgb(45, 139, 220);
    private LinearLayout root, messages;
    private BluetoothAdapter adapter;
    private BluetoothSocket socket;
    private OutputStream output;
    private Thread serverThread, readThread;
    private boolean receiverRegistered = false;
    private TextView status;
    private boolean isHomeScreen = true;
    private final java.util.ArrayList<BluetoothDevice> found = new java.util.ArrayList<>();
    private WifiP2pManager wifiManager;
    private WifiP2pManager.Channel wifiChannel;
    private BroadcastReceiver wifiReceiver;
    private boolean wifiReceiverRegistered = false;
    private final java.util.ArrayList<WifiP2pDevice> wifiPeers = new java.util.ArrayList<>();
    private Socket wifiSocket;
    private ServerSocket wifiServer;
    private OutputStream wifiOutput;
    private TextView wifiStatus;
    private static final int PICK_IMAGE = 501;
    private static final int PICK_FILE = 502;
    private static final String PREFS = "campochat_history";
    private static final String HISTORY_KEY = "messages";
    private final java.util.ArrayList<String> history = new java.util.ArrayList<>();
    private SharedPreferences prefs;
    private boolean chatVisible = false;
    private String deviceCode;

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
        getWindow().setStatusBarColor(Color.rgb(38, 125, 205));
        getWindow().setNavigationBarColor(Color.WHITE);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        try {
            adapter = BluetoothAdapter.getDefaultAdapter();
        } catch (RuntimeException ignored) {
            adapter = null;
        }
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        deviceCode = prefs.getString("device_code", null);
        if (deviceCode == null) {
            String digits = String.valueOf(Math.abs(UUID.randomUUID().getMostSignificantBits())).replaceAll("[^0-9]", "");
            while (digits.length() < 10) digits += "7";
            deviceCode = digits.substring(0, 10);
            prefs.edit().putString("device_code", deviceCode).apply();
        }
        String saved = prefs.getString(HISTORY_KEY, "");
        if (!saved.isEmpty()) history.addAll(java.util.Arrays.asList(saved.split("\\n", -1)));
        createNotificationChannel();
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 45);
        }
        // Wi-Fi Direct se inicializa solo cuando el usuario entra a Conexión.
        // Así evitamos bloquear o cerrar la pantalla principal durante el arranque.
        showHome();
    }

    private boolean ensureWifiReady() {
        try {
            if (wifiManager == null) {
                wifiManager = (WifiP2pManager) getSystemService(Context.WIFI_P2P_SERVICE);
            }
            if (wifiManager == null) return false;
            if (wifiChannel == null) {
                wifiChannel = wifiManager.initialize(this, getMainLooper(), null);
            }
            return wifiChannel != null;
        } catch (RuntimeException e) {
            wifiManager = null;
            wifiChannel = null;
            return false;
        }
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
        root.setBackgroundColor(Color.rgb(242, 248, 255));
        setContentView(root);
        TextView brand = text("CampoChat", 25, Color.WHITE, true);
        brand.setBackgroundColor(Color.rgb(55, 145, 220));
        brand.setPadding(16, 14, 16, 14);
        root.addView(brand);
        isHomeScreen = !showBack;
        if (showBack) compactBackButton();
        TextView sub = text(subtitle, 14, Color.rgb(65, 75, 70), false);
        sub.setPadding(4, 8, 4, 12); root.addView(sub);
    }

    private void compactBackButton() {
        Button back = new Button(this);
        back.setText("← Regresar");
        back.setAllCaps(false);
        back.setTextSize(12);
        back.setMinHeight(0);
        back.setMinimumHeight(0);
        back.setPadding(8, 2, 8, 2);
        back.setTextColor(Color.WHITE);
        back.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(65, 155, 225)));
        back.setOnClickListener(v -> showHome());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.gravity = android.view.Gravity.START;
        p.setMargins(0, 5, 0, 0);
        root.addView(back, p);
    }

    private void button(String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label); b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(65, 155, 225)));
        b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, 6, 0, 6); root.addView(b, p);
    }

    private void showHome() {
        chatVisible = false;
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

        if (history.isEmpty()) {
            TextView chatIcon = text("●", 38, Color.rgb(65, 155, 225), true);
            chatArea.addView(chatIcon);
            TextView emptyTitle = text("Tus conversaciones", 19, Color.rgb(35, 45, 40), true);
            emptyTitle.setPadding(0, 12, 0, 6);
            chatArea.addView(emptyTitle);
            TextView empty = text("Cuando te conectes con otro teléfono, tus chats aparecerán aquí.", 14, Color.DKGRAY, false);
            empty.setGravity(android.view.Gravity.CENTER);
            chatArea.addView(empty);
        } else {
            TextView savedChat = text("●  Conversación reciente", 17, Color.rgb(35, 45, 40), true);
            savedChat.setPadding(12, 16, 12, 8);
            savedChat.setBackgroundColor(Color.WHITE);
            chatArea.addView(savedChat, new LinearLayout.LayoutParams(-1, -2));
            TextView preview = text(history.get(history.size()-1), 13, Color.DKGRAY, false);
            preview.setPadding(12, 0, 12, 14);
            preview.setBackgroundColor(Color.WHITE);
            chatArea.addView(preview, new LinearLayout.LayoutParams(-1, -2));
            Button open = new Button(this);
            open.setText("Abrir conversación");
            open.setAllCaps(false);
            open.setOnClickListener(v -> showChat());
            chatArea.addView(open);
        }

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
        item.setTextColor(Color.rgb(45, 125, 195));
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
        root.addView(text("Tu código CampoChat", 17, Color.rgb(45, 125, 195), true));
        TextView ownCode = text(deviceCode.substring(0, 3) + " " + deviceCode.substring(3, 6) + " " + deviceCode.substring(6), 26, Color.rgb(35, 95, 155), true);
        ownCode.setPadding(0, 8, 0, 12);
        root.addView(ownCode);
        root.addView(text("Este código se conserva en este teléfono aunque cierres o actualices la aplicación.", 13, Color.DKGRAY, false));
        button("Copiar mi código", () -> {
            android.content.ClipboardManager clipboard = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (clipboard != null) { clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Código CampoChat", deviceCode)); toast("Código copiado."); }
        });
        button("Introducir código de otro teléfono", this::showCodeEntry);
        root.addView(text("Estado: " + (socket != null && socket.isConnected() ? "Teléfono conectado" : "Sin teléfono conectado"), 15, socket != null && socket.isConnected() ? blue : Color.rgb(174,104,24), true));
        button("Conectar con otro teléfono (Bluetooth)", this::beginConnection);
        button("Conectar por Wi-Fi Direct", this::startWifiDiscovery);
        button("Esperar conexión por Wi-Fi Direct", this::prepareWifiWait);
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
        root.addView(text("Wi-Fi Direct conecta teléfonos cercanos sin internet ni router. Ambos deben tener Wi-Fi activado.", 13, Color.GRAY, false));
        root.addView(text("Apariencia", 20, Color.BLACK, true));
        root.addView(text("Diseño celeste de CampoChat", 15, Color.DKGRAY, false));
        button("Volver a chats", this::showHome);
    }

    private void showCodeEntry() {
        base("Conectar con código", true);
        root.addView(text("Escribe el código del otro teléfono", 18, Color.BLACK, true));
        EditText codeInput = new EditText(this);
        codeInput.setSingleLine(true);
        codeInput.setHint("000 000 0000");
        codeInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        root.addView(codeInput, new LinearLayout.LayoutParams(-1, -2));
        button("Continuar", () -> {
            String entered = codeInput.getText().toString().replaceAll("[^0-9]", "");
            if (entered.length() != 10) {
                toast("El código debe tener 10 números.");
                return;
            }
            if (entered.equals(deviceCode)) {
                toast("Ese es el código de este mismo teléfono.");
                return;
            }
            toast("Código guardado para la solicitud. Para completar la conexión segura, ambos teléfonos deben aceptar el emparejamiento; esa verificación por código aún requiere implementar el intercambio de identidad.");
            prefs.edit().putString("last_target_code", entered).apply();
        });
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

    private boolean hasWifiPermissions() {
        if (Build.VERSION.SDK_INT >= 33)
            return checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED;
        return Build.VERSION.SDK_INT < 23 || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestWifiPermissions() {
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(new String[]{Manifest.permission.NEARBY_WIFI_DEVICES}, 44);
        else if (Build.VERSION.SDK_INT >= 23)
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 44);
    }

    private void registerWifiReceiver() {
        if (wifiReceiverRegistered || wifiManager == null) return;
        wifiReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();
                if (WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION.equals(action)) {
                    int state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1);
                    setWifiStatus(state == WifiP2pManager.WIFI_P2P_STATE_ENABLED
                            ? "Wi-Fi Direct está activado." : "Activa el Wi-Fi del teléfono.");
                } else if (WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION.equals(action)) {
                    if (hasWifiPermissions()) wifiManager.requestPeers(wifiChannel, peers -> showWifiPeers(peers));
                } else if (WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION.equals(action)) {
                    if (hasWifiPermissions()) wifiManager.requestConnectionInfo(wifiChannel, info -> onWifiConnectionInfo(info));
                } else if (WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION.equals(action)) {
                    setWifiStatus("Buscando teléfonos compatibles…");
                }
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION);
        f.addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION);
        f.addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION);
        f.addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(wifiReceiver, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(wifiReceiver, f);
        wifiReceiverRegistered = true;
    }

    private void setWifiStatus(String value) {
        runOnUiThread(() -> { if (wifiStatus != null) wifiStatus.setText(value); });
    }

    private void showWifiScreen(String subtitle) {
        base(subtitle, true);
        wifiStatus = text("Preparando Wi-Fi Direct…", 14, Color.DKGRAY, false);
        root.addView(wifiStatus);
        button("Buscar teléfonos", this::startWifiDiscovery);
        button("Esperar conexión", this::prepareWifiWait);
        root.addView(text("Teléfonos disponibles", 18, Color.BLACK, true));
    }

    private void startWifiDiscovery() {
        if (!ensureWifiReady()) { toast("No se pudo iniciar Wi-Fi Direct en este teléfono."); return; }
        if (!hasWifiPermissions()) { requestWifiPermissions(); return; }
        showWifiScreen("Conectar por Wi-Fi Direct");
        registerWifiReceiver();
        try {
            wifiManager.discoverPeers(wifiChannel, new WifiP2pManager.ActionListener() {
                @Override public void onSuccess() { setWifiStatus("Buscando teléfonos cercanos…"); }
                @Override public void onFailure(int reason) { setWifiStatus("No se pudo buscar. Revisa que el Wi-Fi esté activado."); }
            });
        } catch (SecurityException e) { toast("Permiso de dispositivos cercanos necesario."); }
    }

    private void prepareWifiWait() {
        if (!ensureWifiReady()) { toast("No se pudo iniciar Wi-Fi Direct en este teléfono."); return; }
        if (!hasWifiPermissions()) { requestWifiPermissions(); return; }
        showWifiScreen("Esperando por Wi-Fi Direct");
        registerWifiReceiver();
        setWifiStatus("Deja esta pantalla abierta. El otro teléfono puede buscarte.");
        try {
            wifiManager.createGroup(wifiChannel, new WifiP2pManager.ActionListener() {
                @Override public void onSuccess() { setWifiStatus("Grupo listo. Esperando que se conecte el otro teléfono…"); }
                @Override public void onFailure(int reason) { setWifiStatus("No se pudo preparar la conexión. Intenta otra vez."); }
            });
        } catch (SecurityException e) { toast("Permiso de dispositivos cercanos necesario."); }
    }

    private void showWifiPeers(WifiP2pDeviceList peers) {
        runOnUiThread(() -> {
            if (root == null) return;
            wifiPeers.clear();
            wifiPeers.addAll(peers.getDeviceList());
            for (WifiP2pDevice device : wifiPeers) {
                Button b = new Button(this);
                b.setAllCaps(false);
                b.setText((device.deviceName == null || device.deviceName.isEmpty() ? "Teléfono cercano" : device.deviceName) + " · Conectar");
                b.setOnClickListener(v -> connectWifiPeer(device));
                root.addView(b);
            }
            if (wifiPeers.isEmpty()) setWifiStatus("Aún no aparecen teléfonos. En el otro activa Wi-Fi y pulsa «Esperar conexión».");
        });
    }

    private void connectWifiPeer(WifiP2pDevice device) {
        if (!hasWifiPermissions()) { requestWifiPermissions(); return; }
        WifiP2pConfig config = new WifiP2pConfig();
        config.deviceAddress = device.deviceAddress;
        setWifiStatus("Solicitando conexión…");
        try {
            wifiManager.connect(wifiChannel, config, new WifiP2pManager.ActionListener() {
                @Override public void onSuccess() { setWifiStatus("Solicitud enviada. Esperando confirmación…"); }
                @Override public void onFailure(int reason) { setWifiStatus("No se pudo conectar. Intenta de nuevo."); }
            });
        } catch (SecurityException e) { toast("Permiso de dispositivos cercanos necesario."); }
    }

    private void onWifiConnectionInfo(WifiP2pInfo info) {
        if (info == null || !info.groupFormed) return;
        setWifiStatus("Teléfonos conectados por Wi-Fi Direct.");
        if (info.isGroupOwner) {
            new Thread(() -> {
                try {
                    wifiServer = new ServerSocket(8988);
                    Socket s = wifiServer.accept();
                    onWifiSocketConnected(s);
                } catch (IOException e) { setWifiStatus("No se pudo abrir el chat Wi-Fi."); }
            }).start();
        } else {
            new Thread(() -> {
                try {
                    Socket s = new Socket();
                    s.connect(new InetSocketAddress(info.groupOwnerAddress, 8988), 15000);
                    onWifiSocketConnected(s);
                } catch (IOException e) { setWifiStatus("No se pudo completar el chat Wi-Fi. Vuelve a conectar."); }
            }).start();
        }
    }

    private void onWifiSocketConnected(Socket s) {
        try {
            wifiSocket = s;
            wifiOutput = s.getOutputStream();
            runOnUiThread(() -> { toast("¡Conectados por Wi-Fi Direct!"); showChat(); });
            Thread readerThread = new Thread(() -> {
                try {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
                    String line;
                    while ((line = reader.readLine()) != null) {
                        final String message = line;
                        runOnUiThread(() -> handleIncoming(message));
                    }
                } catch (IOException e) { runOnUiThread(() -> toast("La conexión Wi-Fi se cerró.")); }
            });
            readerThread.start();
        } catch (IOException e) { setWifiStatus("No se pudo iniciar el chat Wi-Fi."); }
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
                        runOnUiThread(() -> handleIncoming(message));
                    }
                } catch (IOException e) {
                    runOnUiThread(() -> toast("La conexión se cerró."));
                }
            });
            readThread.start();
        } catch (IOException e) { setStatus("Conexión interrumpida."); }
    }

    private void showChat() {
        chatVisible = true;
        base("● Conectados por Wi-Fi Direct / Bluetooth", true);
        ScrollView scroll = new ScrollView(this);
        messages = new LinearLayout(this);
        messages.setOrientation(LinearLayout.VERTICAL);
        messages.setPadding(10, 12, 10, 12);
        messages.setBackgroundColor(Color.rgb(239, 247, 255));
        scroll.setBackgroundColor(Color.rgb(239, 247, 255));
        scroll.addView(messages);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        for (String savedMessage : history) addBubble(savedMessage, false);

        LinearLayout composer = new LinearLayout(this);
        composer.setOrientation(LinearLayout.VERTICAL);
        composer.setPadding(4, 6, 4, 4);
        composer.setBackgroundColor(Color.WHITE);
        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        Button image = new Button(this);
        image.setText("▧ Imágenes"); image.setAllCaps(false); image.setTextSize(11);
        image.setOnClickListener(v -> pickImage());
        Button sticker = new Button(this);
        sticker.setText("☺ Stickers"); sticker.setAllCaps(false); sticker.setTextSize(11);
        sticker.setOnClickListener(v -> showStickerPicker());
        Button file = new Button(this);
        file.setText("▤ Archivo"); file.setAllCaps(false); file.setTextSize(11);
        file.setOnClickListener(v -> pickFile());
        tools.addView(image, new LinearLayout.LayoutParams(0, -2, 1));
        tools.addView(sticker, new LinearLayout.LayoutParams(0, -2, 1));
        tools.addView(file, new LinearLayout.LayoutParams(0, -2, 1));
        composer.addView(tools);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("Escribe un mensaje…");
        row.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        Button send = new Button(this);
        send.setText("➤"); send.setTextSize(20); send.setAllCaps(false);
        send.setTextColor(Color.WHITE);
        send.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(55, 145, 220)));
        row.addView(send);
        composer.addView(row);
        root.addView(composer);

        send.setOnClickListener(v -> {
            String value = input.getText().toString().trim();
            if (value.isEmpty()) return;
            if (sendPayload("TXT:" + value)) {
                addMessage("Tú: " + value);
                input.setText("");
            }
        });
    }

    private boolean sendPayload(String payload) {
        boolean sent = false;
        try {
            byte[] bytes = (payload + "\n").getBytes("UTF-8");
            if (output != null && socket != null && socket.isConnected()) { output.write(bytes); output.flush(); sent = true; }
            if (wifiOutput != null && wifiSocket != null && wifiSocket.isConnected()) { wifiOutput.write(bytes); wifiOutput.flush(); sent = true; }
        } catch (IOException e) { toast("No se pudo enviar. Revisa la conexión."); }
        if (!sent) toast("No hay conexión activa.");
        return sent;
    }

    private void pickImage() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("image/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, PICK_IMAGE);
    }

    private void pickFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, PICK_FILE);
    }

    private void sendSelectedFile(Uri uri, boolean imageFile) {
        try (InputStream in = getContentResolver().openInputStream(uri);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (in == null) throw new IOException("No se pudo abrir el archivo");
            byte[] buffer = new byte[8192]; int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
            byte[] data = out.toByteArray();
            if (data.length > 700000) { toast("El archivo es muy grande. Elige uno menor a 700 KB."); return; }
            String encoded = Base64.getEncoder().encodeToString(data);
            String mime = getContentResolver().getType(uri);
            String name = imageFile ? "imagen" : "archivo";
            String payload = (imageFile ? "IMG:" : "FILE:") + name + ":" + (mime == null ? "application/octet-stream" : mime) + ":" + encoded;
            if (sendPayload(payload)) {
                if (imageFile) addImageMessage(data, true);
                else addMessage("Tú enviaste un archivo: " + name);
            }
        } catch (Exception e) { toast("No se pudo leer o enviar el archivo."); }
    }

    private void showStickerPicker() {
        String[] stickers = {"🌾","🚜","🌱","🌻","🐄","👍","👏","😊","☀️","💧","🌽","🐓"};
        new android.app.AlertDialog.Builder(this)
            .setTitle("Elige un sticker")
            .setItems(stickers, (dialog, which) -> {
                String sticker = stickers[which];
                if (sendPayload("STK:" + sticker)) addStickerMessage(sticker, true);
            }).setNegativeButton("Cancelar", null).show();
    }

    private void handleIncoming(String payload) {
        try {
            if (payload.startsWith("TXT:")) {
                String body = payload.substring(4);
                addMessage("Otro teléfono: " + body);
                notifyIncoming(body);
            }
            else if (payload.startsWith("STK:")) {
                addStickerMessage(payload.substring(4), false);
                notifyIncoming("Sticker recibido");
            }
            else if (payload.startsWith("IMG:") || payload.startsWith("FILE:")) {
                String[] parts = payload.split(":", 4);
                if (parts.length == 4) {
                    byte[] data = Base64.getDecoder().decode(parts[3]);
                    if (payload.startsWith("IMG:")) addImageMessage(data, false);
                    else addMessage("Otro teléfono envió un archivo: " + parts[1] + " (" + parts[2] + ")");
                }
            } else addMessage("Otro teléfono: " + payload);
        } catch (Exception e) { addMessage("No se pudo mostrar un contenido recibido."); }
    }

    private void addImageMessage(byte[] data, boolean mine) {
        if (messages == null) return;
        Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length);
        if (bitmap == null) { addMessage(mine ? "Tú enviaste una imagen" : "Imagen recibida"); return; }
        LinearLayout bubble = new LinearLayout(this);
        bubble.setOrientation(LinearLayout.VERTICAL);
        bubble.setPadding(8, 8, 8, 8);
        bubble.setBackgroundColor(mine ? Color.rgb(216, 237, 255) : Color.WHITE);
        ImageView image = new ImageView(this);
        image.setImageBitmap(bitmap);
        image.setAdjustViewBounds(true);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        bubble.addView(image, new LinearLayout.LayoutParams(-1, 220));
        TextView caption = text(mine ? "Tú · Imagen" : "Imagen recibida", 12, Color.DKGRAY, false);
        bubble.addView(caption);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams((int)(getResources().getDisplayMetrics().widthPixels * .72f), -2);
        p.gravity = mine ? android.view.Gravity.END : android.view.Gravity.START;
        p.setMargins(0, 5, 0, 5);
        messages.addView(bubble, p);
    }

    private void addStickerMessage(String sticker, boolean mine) {
        if (messages == null) return;
        TextView bubble = text(sticker, 48, Color.BLACK, false);
        bubble.setGravity(android.view.Gravity.CENTER);
        bubble.setPadding(14, 8, 14, 8);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.gravity = mine ? android.view.Gravity.END : android.view.Gravity.START;
        p.setMargins(0, 5, 0, 5);
        messages.addView(bubble, p);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode == RESULT_OK && data != null && data.getData() != null) {
            if (requestCode == PICK_IMAGE) sendSelectedFile(data.getData(), true);
            else if (requestCode == PICK_FILE) sendSelectedFile(data.getData(), false);
        }
    }

    private void addMessage(String value) {
        history.add(value);
        if (prefs != null) prefs.edit().putString(HISTORY_KEY, android.text.TextUtils.join("\\n", history)).apply();
        if (messages != null) addBubble(value, true);
    }

    private void addBubble(String value, boolean scrollToEnd) {
        if (messages == null) return;
        TextView bubble = text(value, 15, Color.BLACK, false);
        boolean mine = value.startsWith("Tú:");
        bubble.setBackgroundColor(mine ? Color.rgb(216, 237, 255) : Color.WHITE);
        bubble.setPadding(14, 10, 14, 10);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, 5, 0, 5);
        messages.addView(bubble, p);
        if (scrollToEnd && messages.getParent() instanceof ScrollView) {
            ScrollView parent = (ScrollView) messages.getParent();
            parent.post(() -> parent.fullScroll(View.FOCUS_DOWN));
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel("campochat_messages", "Mensajes de CampoChat", NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("Avisos de mensajes nuevos");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private void notifyIncoming(String message) {
        if (chatVisible) return;
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pending = PendingIntent.getActivity(this, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, "campochat_messages")
                : new Notification.Builder(this);
        builder.setSmallIcon(android.R.drawable.sym_action_chat)
                .setContentTitle("Nuevo mensaje en CampoChat")
                .setContentText(message.length() > 90 ? message.substring(0, 87) + "..." : message)
                .setAutoCancel(true).setContentIntent(pending);
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) manager.notify(1001, builder.build());
    }

    private void toast(String value) { Toast.makeText(this, value, Toast.LENGTH_LONG).show(); }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 44) {
            boolean granted = grantResults.length > 0;
            for (int result : grantResults) granted &= result == PackageManager.PERMISSION_GRANTED;
            if (granted) startWifiDiscovery(); else toast("Se necesita permiso para usar Wi-Fi Direct.");
        }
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
        try { if (wifiSocket != null) wifiSocket.close(); } catch (IOException ignored) {}
        try { if (wifiServer != null) wifiServer.close(); } catch (IOException ignored) {}
        try { if (wifiReceiverRegistered) unregisterReceiver(wifiReceiver); } catch (Exception ignored) {}
    }
}
