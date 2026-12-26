package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.exception.DemasiadasSolicitudesException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Limitador en memoria de ventana deslizante para endpoints sensibles.
 * Adecuado para una sola instancia; en producción distribuida debe
 * sustituirse por un almacén compartido (por ejemplo Redis) o el gateway.
 */
@Service
public class RateLimiterService {

    /** A partir de aquí se descartan las claves vencidas. */
    private static final int MAX_CLAVES = 10_000;

    /** Por clave, el vencimiento de cada petición admitida, del más próximo al más lejano. */
    private final ConcurrentHashMap<String, Deque<Long>> ventanas = new ConcurrentHashMap<>();
    private final AtomicLong proximaLimpieza = new AtomicLong();

    @Value("${app.rate-limit.enabled:true}")
    private boolean activo;

    @Value("${app.rate-limit.auth-requests:20}")
    private int maxPeticiones;

    @Value("${app.rate-limit.auth-window-seconds:60}")
    private long ventanaSegundos;

    @Value("${app.rate-limit.login-per-account:30}")
    private int maxLoginsPorCuenta;

    @Value("${app.rate-limit.recovery-per-account:3}")
    private int maxRecuperacionesPorCuenta;

    @Value("${app.rate-limit.account-window-seconds:900}")
    private long ventanaCuentaSegundos;

    public boolean permitir(String clave) {
        return permitir(clave, maxPeticiones);
    }

    /** Igual que {@link #permitir(String)} con un máximo propio para la clave. */
    public boolean permitir(String clave, int maximo) {
        return permitir(clave, maximo, ventanaSegundos);
    }

    /**
     * Cuenta un intento de acceso contra una cuenta, exista o no, con
     * independencia de la IP: el límite por IP no frena un ataque distribuido.
     * Los navegadores conocidos de la cuenta comparten un cupo aparte, que
     * nadie más puede agotar.
     */
    public void exigirCupoDeLogin(String email, boolean dispositivoConocido) {
        String cuenta = email.trim().toLowerCase(Locale.ROOT);
        String cupo = dispositivoConocido ? "login-conocido|" : "login|";
        if (activo && !permitir(cupo + cuenta, maxLoginsPorCuenta, ventanaCuentaSegundos)) {
            throw new DemasiadasSolicitudesException(ventanaCuentaSegundos);
        }
    }

    /** Evita usar la recuperación para inundar un buzón o agotar la cuota de correo. */
    public boolean permitirRecuperacion(Long usuarioId) {
        return !activo || permitir("recuperacion|" + usuarioId, maxRecuperacionesPorCuenta, ventanaCuentaSegundos);
    }

    private boolean permitir(String clave, int maximo, long segundos) {
        long ahora = System.currentTimeMillis();
        // Una vez por segundo como mucho: recorrer el mapa en cada petición sería el propio abuso.
        long proxima = proximaLimpieza.get();
        if (ventanas.size() >= MAX_CLAVES && ahora >= proxima
                && proximaLimpieza.compareAndSet(proxima, ahora + 1_000)) {
            ventanas.keySet().forEach(otra -> ventanas.computeIfPresent(otra,
                    (k, marcas) -> descartarVencidas(marcas, ahora).isEmpty() ? null : marcas));
        }
        AtomicBoolean admitida = new AtomicBoolean();
        ventanas.compute(clave, (k, previas) -> {
            Deque<Long> marcas = previas == null ? new ArrayDeque<>() : descartarVencidas(previas, ahora);
            if (marcas.size() < maximo) {
                marcas.addLast(ahora + segundos * 1000L);
                admitida.set(true);
            }
            return marcas;
        });
        return admitida.get();
    }

    private static Deque<Long> descartarVencidas(Deque<Long> marcas, long ahora) {
        while (!marcas.isEmpty() && marcas.peekFirst() <= ahora) {
            marcas.pollFirst();
        }
        return marcas;
    }
}