package io.github.jaredmcc4.gtm.services;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limitador en memoria de ventana deslizante para endpoints sensibles.
 * Adecuado para demo local de una instancia; en producción distribuida debe
 * sustituirse por un almacén compartido (por ejemplo Redis) o el gateway.
 */
@Service
public class RateLimiterService {

    private static final int MAX_CLAVES = 10_000;

    private final ConcurrentHashMap<String, Deque<Long>> ventanas = new ConcurrentHashMap<>();

    @Value("${app.rate-limit.auth-requests:20}")
    private int maxPeticiones;

    @Value("${app.rate-limit.auth-window-seconds:60}")
    private long ventanaSegundos;

    public boolean permitir(String clave) {
        return permitir(clave, maxPeticiones);
    }

    /** Igual que {@link #permitir(String)} con un máximo propio para la clave. */
    public boolean permitir(String clave, int maximo) {
        long ahora = System.currentTimeMillis();
        long inicioVentana = ahora - ventanaSegundos * 1000L;
        if (ventanas.size() >= MAX_CLAVES && !ventanas.containsKey(clave)) {
            limpiarVentanasVencidas(inicioVentana);
        }
        Deque<Long> marcas = ventanas.computeIfAbsent(clave, k -> new ArrayDeque<>());
        synchronized (marcas) {
            while (!marcas.isEmpty() && marcas.peekFirst() <= inicioVentana) {
                marcas.pollFirst();
            }
            if (marcas.size() >= maximo) {
                return false;
            }
            marcas.addLast(ahora);
            return true;
        }
    }

    private void limpiarVentanasVencidas(long inicioVentana) {
        ventanas.entrySet().removeIf(entrada -> {
            Deque<Long> marcas = entrada.getValue();
            synchronized (marcas) {
                while (!marcas.isEmpty() && marcas.peekFirst() <= inicioVentana) {
                    marcas.pollFirst();
                }
                return marcas.isEmpty();
            }
        });
    }
}
