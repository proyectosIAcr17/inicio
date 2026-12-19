package com.familia.inicio;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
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
 * Pantalla de inicio sencilla para Android TV, con aspecto de tele de gama alta:
 * - Foto de paisaje a pantalla completa que se mueve muy despacio y cambia cada minuto.
 * - Hora y fecha arriba a la izquierda, con letra fina.
 * - Las apps en tarjetas grandes abajo; Internet, Más apps y Ajustes en círculos arriba a la derecha.
 * - Panel lateral de Internet con letra grande para comprobar y reiniciar el wifi.
 *
 * Mando:
 *   OK                -> abre la app
 *   Mantener OK       -> mover o quitar la app del inicio
 *   Atrás             -> cierra el panel de Internet
 */
public class MainActivity extends Activity {

    private static final String PREFS = "inicio";
    private static final String KEY_FAVS = "favoritas";
    private static final int MAX_FAVS = 5;

    /** Apps por defecto la primera vez: paquete exacto o parte del nombre visible. */
    private static final String[] POR_DEFECTO = {
            "com.google.android.youtube.tv",   // YouTube para TV
            "zapi",                            // Zapi (se busca por nombre)
    };

    /** Fotos de fondo (van dentro de la app; se descargan al compilar desde Wikimedia Commons). */
    private static final String[][] FONDOS = {
            {"fondo1", "Fiordo de Geiranger, Noruega", "Foto: Ximonic (Simo Räsänen), CC BY-SA 3.0"},
            {"fondo2", "Skógafoss, Islandia", "Foto: Martin Falbisoner, CC BY-SA 4.0"},
            {"fondo3", "Lago Moraine, Canadá", "Foto: Gorgo, dominio público"},
            {"fondo4", "Monte Fuji, Japón", "Foto: Ximonic (Simo Räsänen), CC BY-SA 4.0"},
            {"fondo5", "Tre Cime di Lavaredo, Italia", "Foto: Wolfgang Moroder, CC BY-SA 3.0"},
            {"fondo6", "Machu Picchu, Perú", "Foto: Martin St-Amant, CC BY-SA 3.0"},
            {"fondo7", "Picos de Europa, España", "Foto: Mick Stephenson, CC BY-SA 3.0"},
    };
    private static final int CAMBIO_FONDO_MS = 60_000;

    private static final Locale ES = new Locale("es", "ES");
    private static final int NEGRO = Color.rgb(8, 10, 12);
    private static final int TARJETA = Color.argb(140, 40, 44, 50);
    private static final int VERDE = Color.rgb(88, 204, 120);
    private static final int ROJO = Color.rgb(255, 105, 97);

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private Typeface fina, normal, negrita;

    private FrameLayout contenido;
    private TextView reloj, fecha, estadoRed, lugar, credito;
    private LinearLayout filaApps;
    private View btnInternet, btnMas, btnAjustes;
    private ImageView fondoA, fondoB;
    private ObjectAnimator movimiento;
    private int fondoActual = -1;
    private final List<String[]> fondosDisponibles = new ArrayList<>();
    private View primeraTarjeta;

    // Panel de Internet
    private LinearLayout panel;
    private TextView panelEstado, panelAyuda;
    private ProgressBar panelCarga;
    private View panelPrimerBoton;
    private boolean reiniciando = false;

    private final Runnable tic = new Runnable() {
        @Override
        public void run() {
            actualizarReloj();
            actualizarEstadoRed();
            handler.postDelayed(this, 20_000);
        }
    };

    private final Runnable cambiarFondo = new Runnable() {
        @Override
        public void run() {
            siguienteFondo();
            handler.postDelayed(this, CAMBIO_FONDO_MS);
        }
    };

    // ================================================================ Montaje de la pantalla

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        fina = Typeface.create("sans-serif-light", Typeface.NORMAL);
        normal = Typeface.create("sans-serif", Typeface.NORMAL);
        negrita = Typeface.create("sans-serif-medium", Typeface.NORMAL);

        FrameLayout raiz = new FrameLayout(this);
        raiz.setBackgroundColor(NEGRO);
        raiz.setClipChildren(false);

        // 1. Fotos (dos capas para fundir una sobre otra)
        fondoA = imagenFondo();
        fondoB = imagenFondo();
        raiz.addView(fondoA, lleno());
        raiz.addView(fondoB, lleno());

        // 2. Sombras suaves para que el texto se lea sin tapar la foto
        View sombraAbajo = new View(this);
        sombraAbajo.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{Color.argb(235, 0, 0, 0), Color.argb(120, 0, 0, 0), Color.argb(0, 0, 0, 0)}));
        raiz.addView(sombraAbajo, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(380), Gravity.BOTTOM));
        View sombraArriba = new View(this);
        sombraArriba.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.argb(150, 0, 0, 0), Color.argb(0, 0, 0, 0)}));
        raiz.addView(sombraArriba, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(170), Gravity.TOP));

        // 3. Contenido navegable
        contenido = new FrameLayout(this);
        contenido.setClipChildren(false);
        raiz.addView(contenido, lleno());

        // Hora y fecha
        LinearLayout hora = new LinearLayout(this);
        hora.setOrientation(LinearLayout.VERTICAL);
        reloj = texto(64, fina, Color.WHITE);
        reloj.setIncludeFontPadding(false);
        fecha = texto(18, normal, Color.argb(220, 255, 255, 255));
        fecha.setLetterSpacing(0.02f);
        hora.addView(reloj);
        hora.addView(fecha);
        FrameLayout.LayoutParams lpHora = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        lpHora.setMargins(dp(56), dp(36), 0, 0);
        contenido.addView(hora, lpHora);

        // Estado de la red + botones redondos
        LinearLayout arribaDerecha = new LinearLayout(this);
        arribaDerecha.setOrientation(LinearLayout.HORIZONTAL);
        arribaDerecha.setGravity(Gravity.CENTER_VERTICAL);
        arribaDerecha.setClipChildren(false);
        estadoRed = texto(14, normal, Color.argb(220, 255, 255, 255));
        LinearLayout.LayoutParams lpEstado = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lpEstado.setMargins(0, 0, dp(18), dp(18));
        arribaDerecha.addView(estadoRed, lpEstado);
        btnInternet = botonRedondo("Internet", R.drawable.ic_wifi, v -> abrirPanel());
        btnMas = botonRedondo("Más apps", R.drawable.ic_apps, v -> mostrarTodas());
        btnAjustes = botonRedondo("Ajustes", R.drawable.ic_ajustes, v -> abrirAjustes(Settings.ACTION_SETTINGS));
        arribaDerecha.addView(btnInternet);
        arribaDerecha.addView(btnMas);
        arribaDerecha.addView(btnAjustes);
        FrameLayout.LayoutParams lpAD = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        lpAD.setMargins(0, dp(34), dp(44), 0);
        contenido.addView(arribaDerecha, lpAD);

        // Lugar de la foto
        LinearLayout pie = new LinearLayout(this);
        pie.setOrientation(LinearLayout.VERTICAL);
        lugar = texto(24, fina, Color.WHITE);
        credito = texto(11, normal, Color.argb(150, 255, 255, 255));
        pie.addView(lugar);
        pie.addView(credito);
        FrameLayout.LayoutParams lpPie = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
        lpPie.setMargins(dp(56), 0, 0, dp(196));
        contenido.addView(pie, lpPie);

        // Fila de apps
        filaApps = new LinearLayout(this);
        filaApps.setOrientation(LinearLayout.HORIZONTAL);
        filaApps.setClipChildren(false);
        filaApps.setClipToPadding(false);
        FrameLayout.LayoutParams lpFila = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
        lpFila.setMargins(dp(46), 0, 0, dp(40));
        contenido.addView(filaApps, lpFila);

        // 4. Panel de Internet (oculto)
        construirPanel(raiz);

        setContentView(raiz);

        for (String[] f : FONDOS) {
            if (getResources().getIdentifier(f[0], "drawable", getPackageName()) != 0) fondosDisponibles.add(f);
        }
        Collections.shuffle(fondosDisponibles);
    }

    @Override
    protected void onResume() {
        super.onResume();
        pintarApps();
        handler.post(tic);
        if (!fondosDisponibles.isEmpty()) handler.post(cambiarFondo);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tic);
        handler.removeCallbacks(cambiarFondo);
        if (movimiento != null) movimiento.cancel();
    }

    @Override
    public void onBackPressed() {
        if (panel.getVisibility() == View.VISIBLE) cerrarPanel();
        // En una pantalla de inicio, "Atrás" no hace nada más.
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU) { mostrarTodas(); return true; }
        return super.onKeyDown(keyCode, event);
    }

    // ================================================================ Reloj y red

    private void actualizarReloj() {
        Date ahora = new Date();
        reloj.setText(new SimpleDateFormat("HH:mm", ES).format(ahora));
        String f = new SimpleDateFormat("EEEE, d 'de' MMMM", ES).format(ahora);
        fecha.setText(f.substring(0, 1).toUpperCase(ES) + f.substring(1));
    }

    /** Solo mira si hay wifi conectado (no gasta internet). */
    private void actualizarEstadoRed() {
        boolean red = hayRed();
        estadoRed.setText(red ? "● Wifi conectado" : "● Sin wifi");
        estadoRed.setTextColor(red ? Color.argb(220, 255, 255, 255) : ROJO);
    }

    // ================================================================ Fondos

    private ImageView imagenFondo() {
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setAlpha(0f);
        return iv;
    }

    /** Funde la siguiente foto y la acerca muy despacio, como en las teles de gama alta. */
    private void siguienteFondo() {
        if (fondosDisponibles.isEmpty()) return;
        fondoActual = (fondoActual + 1) % fondosDisponibles.size();
        String[] f = fondosDisponibles.get(fondoActual);
        Bitmap bmp = cargar(f[0]);
        if (bmp == null) return;

        final ImageView entra = fondoA.getAlpha() > 0.5f ? fondoB : fondoA;
        final ImageView sale = entra == fondoA ? fondoB : fondoA;
        entra.setImageBitmap(bmp);
        entra.setScaleX(1f);
        entra.setScaleY(1f);
        entra.animate().alpha(1f).setDuration(1800).start();
        sale.animate().alpha(0f).setDuration(1800).withEndAction(() -> sale.setImageDrawable(null)).start();

        if (movimiento != null) movimiento.cancel();
        movimiento = ObjectAnimator.ofPropertyValuesHolder(entra,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.06f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.06f));
        movimiento.setDuration(CAMBIO_FONDO_MS + 2000);
        movimiento.setInterpolator(new LinearInterpolator());
        movimiento.start();

        lugar.setText(f[1]);
        credito.setText(f[2]);
        lugar.setAlpha(0f);
        lugar.animate().alpha(1f).setDuration(1200).setStartDelay(600).start();
    }

    /** Carga la foto ajustada a la pantalla y con poca memoria (el stick tiene 1 GB). */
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

    // ================================================================ Tarjetas de apps

    private void pintarApps() {
        filaApps.removeAllViews();
        Map<String, ResolveInfo> instaladas = appsInstaladas();
        List<String> favs = favoritas(instaladas);
        primeraTarjeta = null;

        for (final String paquete : favs) {
            final ResolveInfo info = instaladas.get(paquete);
            if (info == null) continue;
            View t = tarjeta(info);
            t.setOnClickListener(v -> abrir(paquete));
            t.setOnLongClickListener(v -> { opcionesFavorita(paquete, etiqueta(info)); return true; });
            filaApps.addView(t);
            if (primeraTarjeta == null) primeraTarjeta = t;
        }

        if (primeraTarjeta == null) {
            // Sin apps en el inicio: una tarjeta para añadirlas.
            View t = tarjetaVacia();
            t.setOnClickListener(v -> mostrarTodas());
            filaApps.addView(t);
            primeraTarjeta = t;
        }

        // Navegación con el mando entre la fila de abajo y los círculos de arriba.
        for (int i = 0; i < filaApps.getChildCount(); i++) {
            filaApps.getChildAt(i).setNextFocusUpId(btnInternet.getId());
        }
        btnInternet.setNextFocusDownId(primeraTarjeta.getId());
        btnMas.setNextFocusDownId(primeraTarjeta.getId());
        btnAjustes.setNextFocusDownId(primeraTarjeta.getId());

        if (panel.getVisibility() != View.VISIBLE) primeraTarjeta.requestFocus();
    }

    /** Tarjeta 16:9 con la imagen de la app y su nombre debajo. */
    private View tarjeta(ResolveInfo info) {
        PackageManager pm = getPackageManager();
        Drawable banner = info.activityInfo.loadBanner(pm);
        if (banner == null) banner = info.activityInfo.applicationInfo.loadBanner(pm);

        FrameLayout marco = marcoTarjeta();
        if (banner != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(banner);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            marco.addView(iv, lleno());
        } else {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(info.loadIcon(pm));
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            marco.addView(iv, new FrameLayout.LayoutParams(dp(64), dp(64), Gravity.CENTER));
        }
        return envolverTarjeta(marco, etiqueta(info));
    }

    private View tarjetaVacia() {
        FrameLayout marco = marcoTarjeta();
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(icono(R.drawable.ic_apps));
        marco.addView(iv, new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER));
        return envolverTarjeta(marco, "Añadir apps");
    }

    private FrameLayout marcoTarjeta() {
        FrameLayout marco = new FrameLayout(this);
        GradientDrawable fondo = new GradientDrawable();
        fondo.setCornerRadius(dp(14));
        fondo.setColor(TARJETA);
        marco.setBackground(fondo);
        marco.setClipToOutline(true);
        return marco;
    }

    /** Pone el nombre debajo y el efecto de foco: crece, borde blanco y sombra. */
    private View envolverTarjeta(final FrameLayout marco, String nombre) {
        LinearLayout caja = new LinearLayout(this);
        caja.setId(View.generateViewId());
        caja.setOrientation(LinearLayout.VERTICAL);
        caja.setFocusable(true);
        caja.setClickable(true);
        caja.setClipChildren(false);

        caja.addView(marco, new LinearLayout.LayoutParams(dp(176), dp(99)));

        final View borde = new View(this);
        GradientDrawable linea = new GradientDrawable();
        linea.setCornerRadius(dp(14));
        linea.setStroke(dp(3), Color.WHITE);
        borde.setBackground(linea);
        borde.setAlpha(0f);
        marco.addView(borde, lleno());

        final TextView t = texto(15, normal, Color.argb(170, 255, 255, 255));
        t.setText(nombre);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(dp(2), dp(10), 0, 0);
        caja.addView(t, new LinearLayout.LayoutParams(dp(176), ViewGroup.LayoutParams.WRAP_CONTENT));

        caja.setOnFocusChangeListener((v, foco) -> {
            float s = foco ? 1.1f : 1f;
            marco.animate().scaleX(s).scaleY(s).translationZ(foco ? dp(16) : 0)
                    .setDuration(180).setInterpolator(new DecelerateInterpolator()).start();
            borde.animate().alpha(foco ? 1f : 0f).setDuration(180).start();
            t.animate().translationY(foco ? dp(6) : 0).setDuration(180).start();
            t.setTextColor(foco ? Color.WHITE : Color.argb(170, 255, 255, 255));
            t.setTypeface(foco ? negrita : normal);
        });

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(10), 0, dp(14), 0);
        caja.setLayoutParams(lp);
        return caja;
    }

    /** Botón redondo con icono y texto pequeño debajo. */
    private View botonRedondo(String nombre, int icono, View.OnClickListener accion) {
        LinearLayout caja = new LinearLayout(this);
        caja.setId(View.generateViewId());
        caja.setOrientation(LinearLayout.VERTICAL);
        caja.setGravity(Gravity.CENTER_HORIZONTAL);
        caja.setFocusable(true);
        caja.setClickable(true);
        caja.setClipChildren(false);

        final GradientDrawable circulo = new GradientDrawable();
        circulo.setShape(GradientDrawable.OVAL);
        circulo.setColor(Color.argb(60, 255, 255, 255));
        final FrameLayout bola = new FrameLayout(this);
        bola.setBackground(circulo);
        final ImageView iv = new ImageView(this);
        iv.setImageDrawable(icono(icono));
        iv.setColorFilter(Color.WHITE);
        bola.addView(iv, new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
        caja.addView(bola, new LinearLayout.LayoutParams(dp(54), dp(54)));

        final TextView t = texto(12, normal, Color.argb(200, 255, 255, 255));
        t.setText(nombre);
        t.setPadding(0, dp(6), 0, 0);
        caja.addView(t);

        caja.setOnFocusChangeListener((v, foco) -> {
            circulo.setColor(foco ? Color.WHITE : Color.argb(60, 255, 255, 255));
            iv.setColorFilter(foco ? NEGRO : Color.WHITE);
            bola.animate().scaleX(foco ? 1.12f : 1f).scaleY(foco ? 1.12f : 1f).setDuration(160).start();
            t.setTextColor(foco ? Color.WHITE : Color.argb(200, 255, 255, 255));
        });
        caja.setOnClickListener(accion);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(78), ViewGroup.LayoutParams.WRAP_CONTENT);
        caja.setLayoutParams(lp);
        return caja;
    }

    private Drawable icono(int id) {
        try { return getDrawable(id); } catch (Exception e) { return null; }
    }

    // ================================================================ Panel de Internet

    private void construirPanel(FrameLayout raiz) {
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(44), dp(48), dp(44), dp(40));
        panel.setBackgroundColor(Color.argb(242, 18, 20, 24));
        panel.setVisibility(View.GONE);
        panel.setClickable(true);

        TextView titulo = texto(34, fina, Color.WHITE);
        titulo.setText("Internet");
        panel.addView(titulo);

        LinearLayout fila = new LinearLayout(this);
        fila.setOrientation(LinearLayout.HORIZONTAL);
        fila.setGravity(Gravity.CENTER_VERTICAL);
        fila.setPadding(0, dp(22), 0, dp(6));
        panelCarga = new ProgressBar(this);
        panelCarga.setIndeterminate(true);
        LinearLayout.LayoutParams lpCarga = new LinearLayout.LayoutParams(dp(26), dp(26));
        lpCarga.setMargins(0, 0, dp(12), 0);
        fila.addView(panelCarga, lpCarga);
        panelEstado = texto(22, normal, Color.WHITE);
        fila.addView(panelEstado, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        panel.addView(fila);

        panelAyuda = texto(16, normal, Color.argb(190, 255, 255, 255));
        panelAyuda.setLineSpacing(dp(4), 1f);
        panelAyuda.setPadding(0, dp(10), 0, dp(24));
        panelAyuda.setText(AYUDA_REINICIO);
        panel.addView(panelAyuda);

        panelPrimerBoton = botonPanel("Reiniciar wifi", v -> reiniciarWifi());
        panel.addView(panelPrimerBoton);
        panel.addView(botonPanel("Cambiar de wifi", v -> abrirAjustes(Settings.ACTION_WIFI_SETTINGS)));
        panel.addView(botonPanel("Cerrar", v -> cerrarPanel()));

        raiz.addView(panel, new FrameLayout.LayoutParams(dp(440), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END));
    }

    private static final String AYUDA_REINICIO =
            "Si no funciona, prueba en este orden:\n"
            + "1.  Pulsa «Reiniciar wifi» y espera un minuto.\n"
            + "2.  Desenchufa el router, espera 30 segundos\n     y vuelve a enchufarlo.\n"
            + "3.  Desenchufa el palito de la tele 10 segundos\n     y vuelve a enchufarlo.";

    /** Botón alargado del panel: blanco con letra negra cuando está seleccionado. */
    private View botonPanel(String texto, View.OnClickListener accion) {
        final TextView b = texto(19, negrita, Color.WHITE);
        b.setText(texto);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(dp(24), 0, dp(24), 0);
        b.setFocusable(true);
        b.setClickable(true);
        final GradientDrawable fondo = new GradientDrawable();
        fondo.setCornerRadius(dp(28));
        fondo.setColor(Color.argb(40, 255, 255, 255));
        b.setBackground(fondo);
        b.setOnFocusChangeListener((v, foco) -> {
            fondo.setColor(foco ? Color.WHITE : Color.argb(40, 255, 255, 255));
            b.setTextColor(foco ? NEGRO : Color.WHITE);
            b.animate().scaleX(foco ? 1.03f : 1f).scaleY(foco ? 1.03f : 1f).setDuration(140).start();
        });
        b.setOnClickListener(accion);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        lp.setMargins(0, dp(6), 0, dp(6));
        b.setLayoutParams(lp);
        return b;
    }

    private void abrirPanel() {
        contenido.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        panel.setVisibility(View.VISIBLE);
        panel.setTranslationX(dp(440));
        panel.animate().translationX(0).setDuration(260).setInterpolator(new DecelerateInterpolator()).start();
        panelPrimerBoton.requestFocus();
        if (!reiniciando) comprobarYMostrar(null);
    }

    private void cerrarPanel() {
        panel.animate().translationX(dp(440)).setDuration(220).withEndAction(() -> {
            panel.setVisibility(View.GONE);
            contenido.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
            btnInternet.requestFocus();
        }).start();
    }

    private void ponerEstado(String texto, int color, boolean cargando) {
        panelEstado.setText(texto);
        panelEstado.setTextColor(color);
        panelCarga.setVisibility(cargando ? View.VISIBLE : View.GONE);
    }

    /** Comprueba la conexión y lo enseña en el panel. Si se da "despues", se llama al terminar. */
    private void comprobarYMostrar(Resultado despues) {
        ponerEstado("Comprobando la conexión…", Color.WHITE, true);
        comprobarInternet(estado -> {
            boolean bien = estado.startsWith("✓");
            ponerEstado(estado, bien ? VERDE : ROJO, false);
            actualizarEstadoRed();
            if (despues != null) despues.listo(estado);
        });
    }

    interface Resultado { void listo(String estado); }

    /** Mira si hay wifi y si de verdad llega internet (una petición mínima, solo al pulsar). */
    private void comprobarInternet(Resultado r) {
        new Thread(() -> {
            String estado;
            String red = nombreWifi();
            if (!hayRed()) {
                estado = "✗  No hay conexión wifi";
            } else if (llegaInternet()) {
                estado = "✓  Internet funciona bien" + (red != null ? "\n     " + red : "");
            } else {
                estado = "✗  Hay wifi, pero no llega internet";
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

    /** Apaga y enciende el wifi y va contando en el panel hasta que vuelve (máximo 30 s). */
    private void reiniciarWifi() {
        if (reiniciando) return;
        final WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        boolean ok;
        try { ok = wm.setWifiEnabled(false); } catch (Exception e) { ok = false; }
        if (!ok) {
            ponerEstado("No se ha podido reiniciar desde aquí.\nTe abro los ajustes del wifi.", ROJO, false);
            handler.postDelayed(() -> abrirAjustes(Settings.ACTION_WIFI_SETTINGS), 1500);
            return;
        }
        reiniciando = true;
        ponerEstado("Reiniciando el wifi…", Color.WHITE, true);
        handler.postDelayed(() -> {
            try { wm.setWifiEnabled(true); } catch (Exception ignored) { }
            esperarConexion(0);
        }, 3000);
    }

    private void esperarConexion(int intento) {
        ponerEstado("Conectando de nuevo…", Color.WHITE, true);
        handler.postDelayed(() -> comprobarInternet(estado -> {
            boolean bien = estado.startsWith("✓");
            if (bien || intento >= 9) {
                reiniciando = false;
                ponerEstado(bien ? "✓  ¡Listo! Internet funciona" : "✗  Sigue sin funcionar.\n     Prueba el paso 2.",
                        bien ? VERDE : ROJO, false);
                actualizarEstadoRed();
            } else {
                esperarConexion(intento + 1);
            }
        }), 3000);
    }

    private void abrirAjustes(String accion) {
        try { startActivity(new Intent(accion)); }
        catch (ActivityNotFoundException e) {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            catch (ActivityNotFoundException e2) { aviso("No se pueden abrir los ajustes"); }
        }
    }

    // ================================================================ Apps instaladas y favoritas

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
        prefs.edit().putString(KEY_FAVS, TextUtils.join(",", lista)).apply();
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

    // ================================================================ Menús

    private AlertDialog.Builder dialogo() {
        return new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK);
    }

    private void opcionesFavorita(String paquete, String nombre) {
        String[] opciones = {"Mover a la izquierda", "Mover a la derecha", "Quitar del inicio"};
        dialogo()
                .setTitle(nombre)
                .setItems(opciones, (d, cual) -> {
                    List<String> lista = favoritasGuardadas();
                    int pos = lista.indexOf(paquete);
                    if (pos < 0) return;
                    if (cual == 0 && pos > 0) Collections.swap(lista, pos, pos - 1);
                    else if (cual == 1 && pos < lista.size() - 1) Collections.swap(lista, pos, pos + 1);
                    else if (cual == 2) lista.remove(pos);
                    guardar(lista);
                    pintarApps();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void mostrarTodas() {
        Map<String, ResolveInfo> instaladas = appsInstaladas();
        final List<String> paquetes = new ArrayList<>(instaladas.keySet());
        final Map<String, String> nombres = new HashMap<>();
        for (String p : paquetes) nombres.put(p, etiqueta(instaladas.get(p)));
        paquetes.sort((a, b) -> nombres.get(a).compareToIgnoreCase(nombres.get(b)));

        String[] lista = new String[paquetes.size()];
        for (int i = 0; i < lista.length; i++) lista[i] = nombres.get(paquetes.get(i));

        dialogo()
                .setTitle("Todas las apps")
                .setItems(lista, (d, cual) -> {
                    final String p = paquetes.get(cual);
                    final boolean yaEsta = favoritasGuardadas().contains(p);
                    String[] ops = yaEsta
                            ? new String[]{"Abrir"}
                            : new String[]{"Abrir", "Añadir al inicio"};
                    dialogo()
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
                                pintarApps();
                            })
                            .setNegativeButton("Cancelar", null)
                            .show();
                })
                .setNegativeButton("Cerrar", null)
                .show();
    }

    // ================================================================ Utilidades

    private TextView texto(int sp, Typeface tipo, int color) {
        TextView t = new TextView(this);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTypeface(tipo);
        t.setShadowLayer(8, 0, 1, Color.argb(160, 0, 0, 0));
        return t;
    }

    private FrameLayout.LayoutParams lleno() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void aviso(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }
}
