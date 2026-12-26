package io.github.jaredmcc4.gtm.util;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Aplaza un efecto que la base de datos no puede deshacer hasta que la transacción se confirma, o lo compensa si se revierte. */
public final class TrasConfirmar {

    private TrasConfirmar() {
    }

    /** Deshace un efecto externo solo si la transacción en curso termina revertida. */
    public static void compensarSiSeRevierte(Runnable compensacion) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    compensacion.run();
                }
            }
        });
    }

    public static void ejecutar(Runnable accion) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            accion.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                accion.run();
            }
        });
    }
}