package com.modsim.coursework;

import ua.stetsenkoinna.petriobj.ArcIn;
import ua.stetsenkoinna.petriobj.ArcOut;
import ua.stetsenkoinna.petriobj.ExceptionInvalidTimeDelay;
import ua.stetsenkoinna.petriobj.PetriNet;
import ua.stetsenkoinna.petriobj.PetriP;
import ua.stetsenkoinna.petriobj.PetriT;

import java.util.ArrayList;
import java.util.List;

public final class PetriNetFactory {
    public static final int P1 = 0;
    public static final int P2 = 1;
    public static final int P3 = 2;
    public static final int P4 = 3;
    public static final int P5 = 4;
    public static final int P6 = 5;
    public static final int P7 = 6;
    public static final int P8 = 7;
    public static final int P9 = 8;
    public static final int P10 = 9;
    public static final int P11 = 10;
    public static final int P12 = 11;
    public static final int P13 = 12;
    public static final int P14 = 13;
    public static final int P15 = 14;
    public static final int P16 = 15;
    public static final int P17 = 16;
    public static final int P18 = 17;
    public static final int P19 = 18;
    public static final int P20 = 19;
    public static final int P21 = 20;
    public static final int P22 = 21;
    public static final int P23 = 22;
    public static final int P24 = 23;
    public static final int P25 = 24;
    public static final int P26 = 25;

    public static final int T1 = 0;
    public static final int T2 = 1;
    public static final int T3 = 2;
    public static final int T4 = 3;
    public static final int T5 = 4;
    public static final int T6 = 5;
    public static final int T7 = 6;
    public static final int T8 = 7;
    public static final int T9 = 8;
    public static final int T10 = 9;
    public static final int T11 = 10;
    public static final int T12 = 11;
    public static final int T13 = 12;
    public static final int T14 = 13;
    public static final int T15 = 14;
    public static final int T16 = 15;
    public static final int T17 = 16;
    public static final int T18 = 17;

    public static final List<Integer> PRIORITY_ORDER_INDICES = List.of(
            T14, T15, T17, T18,
            T2, T4,
            T10,
            T11,
            T12,
            T7,
            T8,
            T1, T3, T5, T6, T13, T16, T9
    );

    public static final List<Integer> SINGLE_TIMED_INDICES = List.of(
            T1, T3, T5, T6, T13, T16
    );

    private PetriNetFactory() {
    }

    public static synchronized PetriNet createNet(SimulationConfig config, RandomGenerators rng) {
        PetriP.initNext();
        PetriT.initNext();
        ArcIn.initNext();
        ArcOut.initNext();

        ArrayList<PetriP> dP = new ArrayList<>(26);
        dP.add(new PetriP("P1 Звичайне мовлення", 1));
        dP.add(new PetriP("P2 Рекламна пауза", 0));
        dP.add(new PetriP("P3 Очікування інтервалу", 1));
        dP.add(new PetriP("P4 Завершення інтервалу", 0));
        dP.add(new PetriP("P5 Очікування паузи", 0));
        dP.add(new PetriP("P6 Завершення паузи", 0));
        dP.add(new PetriP("P7 Завершені паузи", 0));
        dP.add(new PetriP("P8 Фаза 1 надходження", 1));
        dP.add(new PetriP("P9 Фаза 2 надходження", 0));
        dP.add(new PetriP("P10 Нове повідомлення", 0));
        dP.add(new PetriP("P11 Надійшло заявок", 0));
        dP.add(new PetriP("P12 Черга заявок", 0));
        dP.add(new PetriP("P13 Запуск таймера", 0));
        dP.add(new PetriP("P14 Спрацювання таймера", 0));
        dP.add(new PetriP("P15 Дозвіл анулювання", 0));
        dP.add(new PetriP("P16 Застарілі заявки", 0));
        dP.add(new PetriP("P17 Канал вільний", 1));
        dP.add(new PetriP("P18 Канал зайнятий", 0));
        dP.add(new PetriP("P19 Початок негайно", 0));
        dP.add(new PetriP("P20 Кінець негайно", 0));
        dP.add(new PetriP("P21 Початок із черги", 0));
        dP.add(new PetriP("P22 Кінець із черги", 0));
        dP.add(new PetriP("P23 Негайно повністю", 0));
        dP.add(new PetriP("P24 Негайно частково", 0));
        dP.add(new PetriP("P25 Із черги повністю", 0));
        dP.add(new PetriP("P26 Із черги частково", 0));

        ArrayList<PetriT> dT = new ArrayList<>(18);
        dT.add(new BroadcastPetriT("T1 Звичайне мовлення", config.tZm(), 0,
                BroadcastPetriT.TransitionKind.SINGLE_TIMED, rng));
        dT.add(new BroadcastPetriT("T2 Початок паузи", 0.0, 10,
                BroadcastPetriT.TransitionKind.IMMEDIATE, rng));
        dT.add(new BroadcastPetriT("T3 Рекламна пауза", config.tP(), 0,
                BroadcastPetriT.TransitionKind.SINGLE_TIMED, rng));
        dT.add(new BroadcastPetriT("T4 Закінчення паузи", 0.0, 10,
                BroadcastPetriT.TransitionKind.IMMEDIATE, rng));

        BroadcastPetriT t5 = new BroadcastPetriT("T5 Ерланг фаза 1", config.erlangPhaseMean(), 0,
                BroadcastPetriT.TransitionKind.SINGLE_TIMED, rng);
        t5.setDistribution("exp", config.erlangPhaseMean());
        dT.add(t5);

        BroadcastPetriT t6 = new BroadcastPetriT("T6 Ерланг фаза 2", config.erlangPhaseMean(), 0,
                BroadcastPetriT.TransitionKind.SINGLE_TIMED, rng);
        t6.setDistribution("exp", config.erlangPhaseMean());
        dT.add(t6);

        dT.add(new BroadcastPetriT("T7 Негайне розміщення", 0.0, 4,
                BroadcastPetriT.TransitionKind.IMMEDIATE, rng));
        dT.add(new BroadcastPetriT("T8 Постановка в чергу", 0.0, 2,
                BroadcastPetriT.TransitionKind.IMMEDIATE, rng));
        dT.add(new BroadcastPetriT("T9 Таймер застарівання", config.tZast(), 0,
                BroadcastPetriT.TransitionKind.MULTI_TIMED, rng));
        dT.add(new BroadcastPetriT("T10 Анулювання таймера", 0.0, 9,
                BroadcastPetriT.TransitionKind.IMMEDIATE, rng));
        dT.add(new BroadcastPetriT("T11 Застарівання заявки", 0.0, 8,
                BroadcastPetriT.TransitionKind.IMMEDIATE, rng));
        dT.add(new BroadcastPetriT("T12 Вибір із черги", 0.0, 6,
                BroadcastPetriT.TransitionKind.IMMEDIATE, rng));

        BroadcastPetriT t13 = new BroadcastPetriT("T13 Трансляція негайно", config.adDurationMean(), 0,
                BroadcastPetriT.TransitionKind.SINGLE_TIMED, rng);
        t13.setDistribution("unif", config.adDurationMean());
        t13.setParamDeviation(config.adDurationHalfRange());
        dT.add(t13);

        dT.add(new BroadcastPetriT("T14 Негайно повністю", 0.0, 11,
                BroadcastPetriT.TransitionKind.IMMEDIATE, rng));
        dT.add(new BroadcastPetriT("T15 Негайно частково", 0.0, 11,
                BroadcastPetriT.TransitionKind.IMMEDIATE, rng));

        BroadcastPetriT t16 = new BroadcastPetriT("T16 Трансляція з черги", config.adDurationMean(), 0,
                BroadcastPetriT.TransitionKind.SINGLE_TIMED, rng);
        t16.setDistribution("unif", config.adDurationMean());
        t16.setParamDeviation(config.adDurationHalfRange());
        dT.add(t16);

        dT.add(new BroadcastPetriT("T17 Із черги повністю", 0.0, 11,
                BroadcastPetriT.TransitionKind.IMMEDIATE, rng));
        dT.add(new BroadcastPetriT("T18 Із черги частково", 0.0, 11,
                BroadcastPetriT.TransitionKind.IMMEDIATE, rng));

        ArrayList<ArcIn> dIn = new ArrayList<>(34);
        dIn.add(new ArcIn(dP.get(P3), dT.get(T1), 1));
        dIn.add(new ArcIn(dP.get(P4), dT.get(T2), 1));
        dIn.add(new ArcIn(dP.get(P1), dT.get(T2), 1));
        dIn.add(new ArcIn(dP.get(P5), dT.get(T3), 1));
        dIn.add(new ArcIn(dP.get(P6), dT.get(T4), 1));
        dIn.add(new ArcIn(dP.get(P2), dT.get(T4), 1));
        dIn.add(new ArcIn(dP.get(P8), dT.get(T5), 1));
        dIn.add(new ArcIn(dP.get(P9), dT.get(T6), 1));
        dIn.add(new ArcIn(dP.get(P10), dT.get(T7), 1));
        dIn.add(new ArcIn(dP.get(P17), dT.get(T7), 1));
        dIn.add(new ArcIn(dP.get(P2), dT.get(T7), 1, true));
        dIn.add(new ArcIn(dP.get(P10), dT.get(T8), 1));
        dIn.add(new ArcIn(dP.get(P13), dT.get(T9), 1));
        dIn.add(new ArcIn(dP.get(P14), dT.get(T10), 1));
        dIn.add(new ArcIn(dP.get(P15), dT.get(T10), 1));
        dIn.add(new ArcIn(dP.get(P14), dT.get(T11), 1));
        dIn.add(new ArcIn(dP.get(P12), dT.get(T11), 1));
        dIn.add(new ArcIn(dP.get(P12), dT.get(T12), 1));
        dIn.add(new ArcIn(dP.get(P17), dT.get(T12), 1));
        dIn.add(new ArcIn(dP.get(P2), dT.get(T12), 1, true));
        dIn.add(new ArcIn(dP.get(P19), dT.get(T13), 1));
        dIn.add(new ArcIn(dP.get(P20), dT.get(T14), 1));
        dIn.add(new ArcIn(dP.get(P18), dT.get(T14), 1));
        dIn.add(new ArcIn(dP.get(P2), dT.get(T14), 1, true));
        dIn.add(new ArcIn(dP.get(P20), dT.get(T15), 1));
        dIn.add(new ArcIn(dP.get(P18), dT.get(T15), 1));
        dIn.add(new ArcIn(dP.get(P1), dT.get(T15), 1, true));
        dIn.add(new ArcIn(dP.get(P21), dT.get(T16), 1));
        dIn.add(new ArcIn(dP.get(P22), dT.get(T17), 1));
        dIn.add(new ArcIn(dP.get(P18), dT.get(T17), 1));
        dIn.add(new ArcIn(dP.get(P2), dT.get(T17), 1, true));
        dIn.add(new ArcIn(dP.get(P22), dT.get(T18), 1));
        dIn.add(new ArcIn(dP.get(P18), dT.get(T18), 1));
        dIn.add(new ArcIn(dP.get(P1), dT.get(T18), 1, true));

        ArrayList<ArcOut> dOut = new ArrayList<>(30);
        dOut.add(new ArcOut(dT.get(T1), dP.get(P4), 1));
        dOut.add(new ArcOut(dT.get(T2), dP.get(P2), 1));
        dOut.add(new ArcOut(dT.get(T2), dP.get(P5), 1));
        dOut.add(new ArcOut(dT.get(T3), dP.get(P6), 1));
        dOut.add(new ArcOut(dT.get(T4), dP.get(P1), 1));
        dOut.add(new ArcOut(dT.get(T4), dP.get(P3), 1));
        dOut.add(new ArcOut(dT.get(T4), dP.get(P7), 1));
        dOut.add(new ArcOut(dT.get(T5), dP.get(P9), 1));
        dOut.add(new ArcOut(dT.get(T6), dP.get(P8), 1));
        dOut.add(new ArcOut(dT.get(T6), dP.get(P10), 1));
        dOut.add(new ArcOut(dT.get(T6), dP.get(P11), 1));
        dOut.add(new ArcOut(dT.get(T7), dP.get(P18), 1));
        dOut.add(new ArcOut(dT.get(T7), dP.get(P19), 1));
        dOut.add(new ArcOut(dT.get(T8), dP.get(P12), 1));
        dOut.add(new ArcOut(dT.get(T8), dP.get(P13), 1));
        dOut.add(new ArcOut(dT.get(T9), dP.get(P14), 1));
        dOut.add(new ArcOut(dT.get(T11), dP.get(P16), 1));
        dOut.add(new ArcOut(dT.get(T12), dP.get(P18), 1));
        dOut.add(new ArcOut(dT.get(T12), dP.get(P21), 1));
        dOut.add(new ArcOut(dT.get(T12), dP.get(P15), 1));
        dOut.add(new ArcOut(dT.get(T13), dP.get(P20), 1));
        dOut.add(new ArcOut(dT.get(T14), dP.get(P17), 1));
        dOut.add(new ArcOut(dT.get(T14), dP.get(P23), 1));
        dOut.add(new ArcOut(dT.get(T15), dP.get(P17), 1));
        dOut.add(new ArcOut(dT.get(T15), dP.get(P24), 1));
        dOut.add(new ArcOut(dT.get(T16), dP.get(P22), 1));
        dOut.add(new ArcOut(dT.get(T17), dP.get(P17), 1));
        dOut.add(new ArcOut(dT.get(T17), dP.get(P25), 1));
        dOut.add(new ArcOut(dT.get(T18), dP.get(P17), 1));
        dOut.add(new ArcOut(dT.get(T18), dP.get(P26), 1));

        try {
            PetriNet net = new PetriNet(SimulationConfig.NET_NAME, dP, dT, dIn, dOut);
            net.validateStructure();
            return net;
        } catch (ExceptionInvalidTimeDelay ex) {
            throw new IllegalStateException("Invalid Petri net structure for " + SimulationConfig.NET_NAME, ex);
        }
    }
}
