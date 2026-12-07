package com.flux.demo.interno;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;

/**
 * As datas do roteiro da demonstração, só a partir de hoje (Fatia 08a, decisão 19). Os dias dos cartões ficam de 1 a 28:
 * nenhum mês corta o dia, e as faturas de todos os meses têm as datas padrão do CalendarioDoCartao.
 */
record DatasDaDemo(LocalDate hoje, LocalDate inicio, Dias sol, Dias lua, int diaDaAgua, int diaDoSpotify,
                   LocalDate seguroDoCarro, LocalDate ultimoDoMes) {

    /** O fechamento e o vencimento da fatura de referência (a aberta do Sol, a fechada do Lua) e os dias do cartão. */
    record Dias(LocalDate fechamento, LocalDate vencimento) {

        int diaFechamento() {
            return fechamento.getDayOfMonth();
        }

        int diaVencimento() {
            return vencimento.getDayOfMonth();
        }

        YearMonth mes() {
            return YearMonth.from(vencimento);
        }
    }

    static DatasDaDemo de(LocalDate hoje) {
        return new DatasDaDemo(hoje, hoje.minusMonths(12).withDayOfMonth(1), sol(hoje), lua(hoje),
                hoje.minusDays(3).getDayOfMonth(), hoje.getDayOfMonth(),
                YearMonth.from(hoje).plusMonths(1).atDay(4), YearMonth.from(hoje).atEndOfMonth());
    }

    /** Cartão Sol: a fatura aberta fecha o quanto antes depois de hoje (amanhã, se der) e vence 7 dias depois. */
    static Dias sol(LocalDate hoje) {
        for (int depois = 1; ; depois++) {
            LocalDate fechamento = hoje.plusDays(depois);
            LocalDate vencimento = fechamento.plusDays(7);
            if (fechamento.getDayOfMonth() <= 28 && vencimento.getDayOfMonth() <= 28) {
                return new Dias(fechamento, vencimento);
            }
        }
    }

    /**
     * Cartão Lua: a fatura fechada a pagar vence o quanto antes a partir de 3 dias depois de hoje e fechou o quanto antes a
     * partir de 5 dias antes de hoje.
     */
    static Dias lua(LocalDate hoje) {
        for (int vence = 3; ; vence++) {
            LocalDate vencimento = hoje.plusDays(vence);
            if (vencimento.getDayOfMonth() > 28) {
                continue;
            }
            for (int fechou = 5; fechou <= 8; fechou++) {
                LocalDate fechamento = hoje.minusDays(fechou);
                if (fechamento.getDayOfMonth() <= 28) {
                    return new Dias(fechamento, vencimento);
                }
            }
        }
    }

    /** A sexta-feira da Diarista na semana (de segunda a domingo) da data. */
    static LocalDate sextaDaSemana(LocalDate data) {
        return data.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY));
    }
}
