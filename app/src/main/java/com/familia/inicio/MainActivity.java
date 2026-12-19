package com.familia.inicio;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pantalla de inicio muy sencilla para Android TV.
 * - Reloj y fecha grandes.
 * - Solo las apps elegidas, en botones grandes.
 * - Sin anuncios, sin recomendaciones, sin vídeos de fondo: no usa internet para nada.
 *
 * Mando:
 *   OK                -> abre la app
 *   Mantener OK       -> mover o quitar la app del inicio
 *   "Más apps"        -> ver todas y añadir alguna al inicio
 */
public class MainActivity extends Activity {

    private static final String PREFS = "inicio";
    private static final String KEY_FAVS = "favoritas";
    private static final int MAX_FAVS = 5;
    private static final int COLUMNAS = 4;

    /**
     * Apps que se ponen por defecto la primera vez, en este orden, si están instaladas.
     * Cada entrada puede ser el nombre del paquete exacto o parte del nombre visible
     * de la app (sin distinguir mayúsculas).
     */
    private static final String[] POR_DEFECTO = {
            "com.google.android.youtube.tv",   // YouTube para TV
            "zapi",                            // Zapi (se busca por nombre)
    };

    /**
     * Fotos de fondo (se descargan al compilar desde Wikimedia Commons y van dentro de la app,
     * así que no gastan internet en la tele). Nombre del recurso, lugar y crédito de la foto.
     */
    private static final String[][] FONDOS = {
            {"fondo1", "Noruega · Fiordo de Geiranger", "Foto: Ximonic (Simo Räsänen), CC BY-SA 3.0"},
            {"fondo2", "Islandia · Cascada de Skógafoss", "Foto: Martin Falbisoner, CC BY-SA 4.0"},
            {"fondo3", "Canadá · Lago Moraine", "Foto: Gorgo, dominio público"},
            {"fondo4", "Japón · Monte Fuji", "Foto: Ximonic (Simo Räsänen), CC BY-SA 4.0"},
            {"fondo5", "Italia · Tre Cime di Lavaredo", "Foto: Wolfgang Moroder, CC BY-SA 3.0"},
            {"fondo6", "Perú · Machu Picchu", "Foto: Martin St-Amant, CC BY-SA 3.0"},
            {"fondo7", "España · Picos de Europa", "Foto: Mick Stephenson, CC BY-SA 3.0"},
    };
    private static final int CAMBIO_FONDO_MS = 60_000;

    private static final Locale ES = new Locale("es", "ES");
    private static final int FONDO = Color.rgb(18, 24, 32);
    private static final int BOTON = Color.argb(200, 30, 40, 52);
    private static final int BOTON_FOCO = Color.rgb(30, 120, 200);

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView reloj;
    private TextView fecha;
    private GridLayout rejilla;
    private SharedPreferences prefs;
    private ImageView fondoA, fondoB;
    private TextView lugar;
    private int fondoActual = -1;
    private final List<String[]> fondosDisponibles = new ArrayList<>();

    private final Runnable cambiarFondo = new Runnable() {
        @Override
        public void run() {
            siguienteFondo();
            handler.postDelayed(this, CAMBIO_FONDO_MS);
        }
    };

    private final Runnable tic = new Runnable() {
        @Override
        public void run() {
            actualizarReloj();
            handler.postDelayed(this, 20_000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setGravity(Gravity.CENTER_HORIZONTAL);
        raiz.setPadding(dp(48), dp(20), dp(48), dp(20));
        raiz.setClipChildren(false);

        reloj = texto(60, true);
        fecha = texto(24, false);
        reloj.setShadowLayer(12, 0, 2, Color.BLACK);
        fecha.setShadowLayer(8, 0, 1, Color.BLACK);
        fecha.setTextColor(Color.rgb(190, 200, 210));
        raiz.addView(reloj);
        raiz.addView(fecha);

        rejilla = new GridLayout(this);
        rejilla.setColumnCount(COLUMNAS);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(20);
        rejilla.setClipChildren(false);
        raiz.addView(rejilla, lp);

        // Por si la tele usa letra grande: se puede bajar con el mando.
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(raiz);

        // Capas: foto de fondo (dos, para fundir una con otra), velo oscuro, contenido y lugar.
        FrameLayout capas = new FrameLayout(this);
        capas.setBackgroundColor(FONDO);
        fondoA = imagenFondo();
        fondoB = imagenFondo();
        capas.addView(fondoA, lleno());
        capas.addView(fondoB, lleno());
        View velo = new View(this);
        velo.setBackgroundColor(Color.argb(110, 0, 0, 0));
        capas.addView(velo, lleno());
        capas.addView(scroll, lleno());

        lugar = new TextView(this);
        lugar.setTextColor(Color.rgb(225, 230, 235));
        lugar.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        lugar.setShadowLayer(6, 0, 1, Color.BLACK);
        lugar.setGravity(Gravity.END);
        FrameLayout.LayoutParams lpLugar = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END);
        lpLugar.setMargins(0, 0, dp(24), dp(14));
        capas.addView(lugar, lpLugar);
        setContentView(capas);

        for (String[] f : FONDOS) {
            if (getResources().getIdentifier(f[0], "drawable", getPackageName()) != 0) fondosDisponibles.add(f);
        }
        Collections.shuffle(fondosDisponibles);
    }

    @Override
    protected void onResume() {
        super.onResume();
        pintarBotones();
        handler.post(tic);
        if (!fondosDisponibles.isEmpty()) handler.post(cambiarFondo);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tic);
        handler.removeCallbacks(cambiarFondo);
    }

    /** En una pantalla de inicio, "Atrás" no debe hacer nada. */
    @Override
    public void onBackPressed() { }

    // ---------------------------------------------------------------- Reloj

    private void actualizarReloj() {
        Date ahora = new Date();
        reloj.setText(new SimpleDateFormat("HH:mm", ES).format(ahora));
        String f = new SimpleDateFormat("EEEE, d 'de' MMMM", ES).format(ahora);
        fecha.setText(f.substring(0, 1).toUpperCase(ES) + f.substring(1));
    }

    // ---------------------------------------------------------------- Fondos

    private ImageView imagenFondo() {
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setAlpha(0f);
        return iv;
    }

    private FrameLayout.LayoutParams lleno() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    /** Pone la siguiente foto fundiéndola sobre la anterior. */
    private void siguienteFondo() {
        if (fondosDisponibles.isEmpty()) return;
        fondoActual = (fondoActual + 1) % fondosDisponibles.size();
        String[] f = fondosDisponibles.get(fondoActual);
        Bitmap bmp = cargar(f[0]);
        if (bmp == null) return;

        final ImageView entra = fondoA.getAlpha() > 0.5f ? fondoB : fondoA;
        final ImageView sale = entra == fondoA ? fondoB : fondoA;
        entra.setImageBitmap(bmp);
        entra.animate().alpha(1f).setDuration(1500).start();
        sale.animate().alpha(0f).setDuration(1500).withEndAction(() -> sale.setImageDrawable(null)).start();
        lugar.setText(f[1] + "\n" + f[2]);
    }

    /** Carga la foto ajustada a la pantalla y con poca memoria (el stick tiene solo 1 GB). */
    private Bitmap cargar(String nombre) {
        int id = getResources().getIdentifier(nombre, "drawable", getPackageName());
        if (id == 0) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeResource(getResources(), id, o);
        int ancho = getResources().getDisplayMetrics().widthPixels;
        int escala = 1;
        while (o.outWidth / (escala * 2) >= ancho) escala *= 2;
        o.inJustDecodeBounds = false;
        o.inSampleSize = escala;
        o.inPreferredConfig = Bitmap.Config.RGB_565;
        try {
            return BitmapFactory.decodeResource(getResources(), id, o);
        } catch (OutOfMemoryError e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- Botones

    private void pintarBotones() {
        rejilla.removeAllViews();
        Map<String, ResolveInfo> instaladas = appsInstaladas();
        List<String> favs = favoritas(instaladas);

        View primero = null;
        for (final String paquete : favs) {
            ResolveInfo info = instaladas.get(paquete);
            if (info == null) continue;
            View b = boton(etiqueta(info), imagen(info));
            b.setOnClickListener(v -> abrir(paquete));
            b.setOnLongClickListener(v -> { opcionesFavorita(paquete, etiqueta(info)); return true; });
            rejilla.addView(b);
            if (primero == null) primero = b;
        }

        View internet = boton("Internet", null);
        ((TextView) internet.findViewWithTag("icono_texto")).setText("📶");
        internet.setOnClickListener(v -> mostrarInternet());
        rejilla.addView(internet);

        View mas = boton("Más apps", null);
        ((TextView) mas.findViewWithTag("icono_texto")).setText("+");
        mas.setOnClickListener(v -> mostrarTodas());
        rejilla.addView(mas);

        View ajustes = boton("Ajustes", null);
        ((TextView) ajustes.findViewWithTag("icono_texto")).setText("⚙");
        ajustes.setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            catch (ActivityNotFoundException e) { aviso("No se pueden abrir los ajustes"); }
        });
        rejilla.addView(ajustes);

        (primero != null ? primero : mas).requestFocus();
    }

    /** Crea un botón grande: imagen arriba, nombre abajo. Si no hay imagen, muestra un símbolo. */
    private View boton(String nombre, Drawable imagen) {
        LinearLayout caja = new LinearLayout(this);
        caja.setOrientation(LinearLayout.VERTICAL);
        caja.setGravity(Gravity.CENTER);
        caja.setFocusable(true);
        caja.setClickable(true);
        caja.setPadding(dp(10), dp(10), dp(10), dp(8));

        final GradientDrawable fondo = new GradientDrawable();
        fondo.setCornerRadius(dp(16));
        fondo.setColor(BOTON);
        caja.setBackground(fondo);

        if (imagen != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(imagen);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            caja.addView(iv, new LinearLayout.LayoutParams(dp(160), dp(90)));
        } else {
            TextView simbolo = texto(56, true);
            simbolo.setTag("icono_texto");
            caja.addView(simbolo, new LinearLayout.LayoutParams(dp(160), dp(90)));
        }

        TextView t = texto(22, true);
        t.setText(nombre);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(0, dp(8), 0, 0);
        caja.addView(t, new LinearLayout.LayoutParams(dp(160), ViewGroup.LayoutParams.WRAP_CONTENT));

        // Al tener el foco: se agranda y se pone azul con borde blanco, para que se vea claro.
        caja.setOnFocusChangeListener((v, foco) -> {
            fondo.setColor(foco ? BOTON_FOCO : BOTON);
            fondo.setStroke(foco ? dp(4) : 0, Color.WHITE);
            v.animate().scaleX(foco ? 1.08f : 1f).scaleY(foco ? 1.08f : 1f).setDuration(120).start();
        });

        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.setMargins(dp(10), dp(10), dp(10), dp(10));
        caja.setLayoutParams(lp);
        return caja;
    }

    // ---------------------------------------------------------------- Apps

    /** Apps que se pueden abrir desde la tele (y, si no, las de móvil), sin incluir esta. */
    private Map<String, ResolveInfo> appsInstaladas() {
        PackageManager pm = getPackageManager();
        Map<String, ResolveInfo> mapa = new LinkedHashMap<>();
        for (String categoria : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(categoria);
            for (ResolveInfo ri : pm.queryIntentActivities(i, 0)) {
                String p = ri.activityInfo.packageName;
                if (!p.equals(getPackageName()) && !mapa.containsKey(p)) mapa.put(p, ri);
            }
        }
        return mapa;
    }

    private List<String> favoritas(Map<String, ResolveInfo> instaladas) {
        List<String> lista = new ArrayList<>();
        String guardadas = prefs.getString(KEY_FAVS, null);
        if (guardadas == null) {
            // Primera vez: poner las conocidas que estén instaladas.
            for (String buscada : POR_DEFECTO) {
                String encontrada = buscar(buscada, instaladas);
                if (encontrada != null && !lista.contains(encontrada)) lista.add(encontrada);
            }
            guardar(lista);
        } else if (!guardadas.isEmpty()) {
            for (String p : guardadas.split(",")) if (instaladas.containsKey(p)) lista.add(p);
        }
        return lista;
    }

    /** Busca una app por paquete exacto o, si no, por parte de su nombre visible. */
    private String buscar(String buscada, Map<String, ResolveInfo> instaladas) {
        if (instaladas.containsKey(buscada)) return buscada;
        String b = buscada.toLowerCase(ES);
        for (Map.Entry<String, ResolveInfo> e : instaladas.entrySet()) {
            if (etiqueta(e.getValue()).toLowerCase(ES).contains(b)) return e.getKey();
        }
        return null;
    }

    private List<String> favoritasGuardadas() {
        List<String> lista = new ArrayList<>();
        String g = prefs.getString(KEY_FAVS, "");
        if (g != null && !g.isEmpty()) Collections.addAll(lista, g.split(","));
        return lista;
    }

    private void guardar(List<String> lista) {
        prefs.edit().putString(KEY_FAVS, android.text.TextUtils.join(",", lista)).apply();
    }

    private void abrir(String paquete) {
        PackageManager pm = getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(paquete);
        if (i == null) i = pm.getLaunchIntentForPackage(paquete);
        if (i == null) { aviso("No se puede abrir"); return; }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(i); } catch (ActivityNotFoundException e) { aviso("No se puede abrir"); }
    }

    private String etiqueta(ResolveInfo info) {
        return info.loadLabel(getPackageManager()).toString();
    }

    /** Usa el banner de TV si la app lo tiene (se ve mejor); si no, su icono. */
    private Drawable imagen(ResolveInfo info) {
        PackageManager pm = getPackageManager();
        Drawable d = info.activityInfo.loadBanner(pm);
        if (d == null) {
            ApplicationInfo ai = info.activityInfo.applicationInfo;
            d = ai.loadBanner(pm);
        }
        return d != null ? d : info.loadIcon(pm);
    }

    // ---------------------------------------------------------------- Menús

    private void opcionesFavorita(String paquete, String nombre) {
        String[] opciones = {"Mover a la izquierda", "Mover a la derecha", "Quitar del inicio"};
        new AlertDialog.Builder(this)
                .setTitle(nombre)
                .setItems(opciones, (d, cual) -> {
                    List<String> lista = favoritasGuardadas();
                    int pos = lista.indexOf(paquete);
                    if (pos < 0) return;
                    if (cual == 0 && pos > 0) Collections.swap(lista, pos, pos - 1);
                    else if (cual == 1 && pos < lista.size() - 1) Collections.swap(lista, pos, pos + 1);
                    else if (cual == 2) lista.remove(pos);
                    guardar(lista);
                    pintarBotones();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    /** Lista de todas las apps: al elegir una, se puede abrir o añadir al inicio. */
    private void mostrarTodas() {
        Map<String, ResolveInfo> instaladas = appsInstaladas();
        final List<String> paquetes = new ArrayList<>(instaladas.keySet());
        final Map<String, String> nombres = new HashMap<>();
        for (String p : paquetes) nombres.put(p, etiqueta(instaladas.get(p)));
        paquetes.sort((a, b) -> nombres.get(a).compareToIgnoreCase(nombres.get(b)));

        String[] lista = new String[paquetes.size()];
        for (int i = 0; i < lista.length; i++) lista[i] = nombres.get(paquetes.get(i));

        new AlertDialog.Builder(this)
                .setTitle("Todas las apps")
                .setItems(lista, (d, cual) -> {
                    final String p = paquetes.get(cual);
                    final boolean yaEsta = favoritasGuardadas().contains(p);
                    String[] ops = yaEsta
                            ? new String[]{"Abrir"}
                            : new String[]{"Abrir", "Añadir al inicio"};
                    new AlertDialog.Builder(this)
                            .setTitle(nombres.get(p))
                            .setItems(ops, (d2, op) -> {
                                if (op == 0) { abrir(p); return; }
                                List<String> favs = favoritasGuardadas();
                                if (favs.size() >= MAX_FAVS) {
                                    aviso("Máximo " + MAX_FAVS + " apps. Quita una primero.");
                                    return;
                                }
                                favs.add(p);
                                guardar(favs);
                                pintarBotones();
                            })
                            .setNegativeButton("Cancelar", null)
                            .show();
                })
                .setNegativeButton("Cerrar", null)
                .show();
    }

    // ---------------------------------------------------------------- Internet

    /** Ventana sencilla: dice si hay internet y deja reiniciar o cambiar el wifi. */
    private void mostrarInternet() {
        final AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("Internet")
                .setMessage("Comprobando la conexión…")
                .setPositiveButton("Reiniciar wifi", (x, y) -> reiniciarWifi())
                .setNeutralButton("Cambiar de wifi", (x, y) -> abrirAjustesWifi())
                .setNegativeButton("Cerrar", null)
                .create();
        d.show();
        comprobarInternet(estado -> {
            if (d.isShowing()) d.setMessage(estado + "\n\n" + AYUDA_REINICIO);
        });
    }

    private static final String AYUDA_REINICIO =
            "Si sigue sin funcionar:\n"
            + "1. Pulsa \"Reiniciar wifi\" y espera un minuto.\n"
            + "2. Desenchufa el router, espera 30 segundos y vuelve a enchufarlo.\n"
            + "3. Desenchufa el palito de la tele 10 segundos y vuelve a enchufarlo.";

    interface Resultado { void listo(String estado); }

    /** Mira si hay wifi y si de verdad llega internet (una petición mínima, solo al pulsar). */
    private void comprobarInternet(Resultado r) {
        new Thread(() -> {
            String estado;
            String red = nombreWifi();
            if (!hayRed()) {
                estado = "✗ No hay conexión wifi.";
            } else if (llegaInternet()) {
                estado = "✓ Internet funciona bien" + (red != null ? " (" + red + ")." : ".");
            } else {
                estado = "✗ Conectado al wifi" + (red != null ? " " + red : "") + ", pero no llega internet.";
            }
            final String fin = estado;
            handler.post(() -> r.listo(fin));
        }).start();
    }

    private boolean hayRed() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        NetworkInfo ni = cm != null ? cm.getActiveNetworkInfo() : null;
        return ni != null && ni.isConnected();
    }

    private boolean llegaInternet() {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL("https://www.google.com/generate_204").openConnection();
            c.setConnectTimeout(4000);
            c.setReadTimeout(4000);
            c.setUseCaches(false);
            int code = c.getResponseCode();
            c.disconnect();
            return code == 204 || code == 200;
        } catch (Exception e) {
            return false;
        }
    }

    private String nombreWifi() {
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
            WifiInfo wi = wm.getConnectionInfo();
            String ssid = wi != null ? wi.getSSID() : null;
            if (ssid == null || ssid.contains("unknown")) return null;
            return ssid.replace("\"", "");
        } catch (Exception e) {
            return null;
        }
    }

    /** Apaga y enciende el wifi, espera a que vuelva y dice cómo ha ido. */
    private void reiniciarWifi() {
        final WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        boolean ok;
        try { ok = wm.setWifiEnabled(false); } catch (Exception e) { ok = false; }
        if (!ok) {
            aviso("No se ha podido reiniciar el wifi desde aquí. Te abro los ajustes del wifi.");
            abrirAjustesWifi();
            return;
        }
        aviso("Reiniciando el wifi… espera un momento");
        handler.postDelayed(() -> {
            try { wm.setWifiEnabled(true); } catch (Exception ignored) { }
            esperarConexion(0);
        }, 3000);
    }

    /** Comprueba cada 3 segundos (hasta 30) si ha vuelto internet. */
    private void esperarConexion(int intento) {
        handler.postDelayed(() -> comprobarInternet(estado -> {
            boolean bien = estado.startsWith("✓");
            if (bien || intento >= 9) {
                new AlertDialog.Builder(this)
                        .setTitle(bien ? "¡Listo!" : "Sigue sin funcionar")
                        .setMessage(bien ? estado : estado + "\n\n" + AYUDA_REINICIO)
                        .setPositiveButton("Vale", null)
                        .show();
            } else {
                esperarConexion(intento + 1);
            }
        }), 3000);
    }

    private void abrirAjustesWifi() {
        try { startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)); }
        catch (ActivityNotFoundException e) {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            catch (ActivityNotFoundException e2) { aviso("No se pueden abrir los ajustes"); }
        }
    }

    // ---------------------------------------------------------------- Utilidades

    private TextView texto(int sp, boolean negrita) {
        TextView t = new TextView(this);
        t.setTextColor(Color.WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setGravity(Gravity.CENTER);
        if (negrita) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void aviso(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // El botón de menú del mando también abre "Más apps".
        if (keyCode == KeyEvent.KEYCODE_MENU) { mostrarTodas(); return true; }
        return super.onKeyDown(keyCode, event);
    }
}
