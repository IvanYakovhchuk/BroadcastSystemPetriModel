package com.modsim.coursework;

import ua.stetsenkoinna.petriobj.PetriNet;
import ua.stetsenkoinna.petriobj.PetriP;
import ua.stetsenkoinna.petriobj.PetriSim;
import ua.stetsenkoinna.petriobj.PetriT;
import ua.stetsenkoinna.petriobj.StateTime;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class BroadcastPetriSim extends PetriSim {

    private final SimulationConfig config;
    private final PetriP[] places;
    private final BroadcastPetriT[] transitions;
    private final List<BroadcastPetriT> priorityOrderedTransitions;
    private final List<BroadcastPetriT> singleTimedTransitions;
    private final BroadcastPetriT t9Transition;

    private double tKinPauzy;
    private double dFakt;
    private double revenueR;
    private double accumulatedPauseTime;
    private double integratedQueueArea;
    private boolean statsActive;
    private long totalEvents;

    public BroadcastPetriSim(PetriNet net, SimulationConfig config) {
        super(net, new StateTime());
        this.config = config;
        this.places = net.getListP();

        PetriT[] rawT = net.getListT();
        this.transitions = new BroadcastPetriT[rawT.length];
        for (int i = 0; i < rawT.length; i++) {
            this.transitions[i] = (BroadcastPetriT) rawT[i];
        }

        List<BroadcastPetriT> ordered = new ArrayList<>(PetriNetFactory.PRIORITY_ORDER_INDICES.size());
        for (int idx : PetriNetFactory.PRIORITY_ORDER_INDICES) {
            ordered.add(this.transitions[idx]);
        }
        this.priorityOrderedTransitions = List.copyOf(ordered);

        List<BroadcastPetriT> singles = new ArrayList<>(PetriNetFactory.SINGLE_TIMED_INDICES.size());
        for (int idx : PetriNetFactory.SINGLE_TIMED_INDICES) {
            singles.add(this.transitions[idx]);
        }
        this.singleTimedTransitions = List.copyOf(singles);
        this.t9Transition = this.transitions[PetriNetFactory.T9];

        this.tKinPauzy = 0.0;
        this.dFakt = 0.0;
        this.revenueR = 0.0;
        this.accumulatedPauseTime = 0.0;
        this.integratedQueueArea = 0.0;
        this.statsActive = (config.tPer() == 0.0);
        this.totalEvents = 0L;
    }

    @Override
    public PetriT doConflikt(ArrayList<PetriT> activeTransitions) {
        for (BroadcastPetriT candidate : priorityOrderedTransitions) {
            if (activeTransitions.contains(candidate)) {
                return candidate;
            }
        }
        return super.doConflikt(activeTransitions);
    }

    public SimulationResult simulate(EventLogger logger, Consumer<BroadcastPetriSim> stepObserver) {
        double t = 0.0;
        double tPer = config.tPer();
        double tKin = config.tKin();

        setSimulationTime(tKin);
        setTimeCurr(0.0);

        executePriorityEntries(0.0, logger);
        if (stepObserver != null) {
            stepObserver.accept(this);
        }

        while (t < tKin - SimulationConfig.EPS) {
            eventMin();
            double tEvent = getTimeMin();
            if (tEvent == Double.MAX_VALUE) {
                break;
            }

            double tNext = (!statsActive && tEvent > tPer + SimulationConfig.EPS)
                    ? tPer
                    : Math.min(tEvent, tKin);

            double dt = tNext - t;
            if (statsActive && dt > 0.0) {
                if (places[PetriNetFactory.P2].getMark() == 1) {
                    accumulatedPauseTime += dt;
                }
                int queueLen = places[PetriNetFactory.P12].getMark();
                if (queueLen > 0) {
                    integratedQueueArea += queueLen * dt;
                }
            }

            t = tNext;
            setTimeCurr(t);

            if (SimulationEngine.isEqual(t, tEvent) && t < tKin - SimulationConfig.EPS) {
                executeExits(t, logger);
                executePriorityEntries(t, logger);
            }

            if (!statsActive && SimulationEngine.isEqual(t, tPer)) {
                resetStatistics();
                statsActive = true;
                if (logger != null) {
                    logger.log(t, "RESET (кінець перехідного періоду)", this);
                }
            }

            if (stepObserver != null) {
                stepObserver.accept(this);
            }
        }

        double totalCostC = config.cMov() * accumulatedPauseTime;
        double annualProfitP = (revenueR - totalCostC) * (config.tDob() * config.dRik()) / config.tMod();
        double paybackPeriodT = annualProfitP > 0.0
                ? config.capexS() / annualProfitP
                : Double.POSITIVE_INFINITY;
        double avgQueueLength = integratedQueueArea / config.tMod();

        return new SimulationResult(
                getNet().getName(),
                config,
                annualProfitP,
                paybackPeriodT,
                revenueR,
                totalCostC,
                accumulatedPauseTime,
                getMark(PetriNetFactory.P7),
                getMark(PetriNetFactory.P11),
                getMark(PetriNetFactory.P12),
                getMark(PetriNetFactory.P16),
                getMark(PetriNetFactory.P23),
                getMark(PetriNetFactory.P24),
                getMark(PetriNetFactory.P25),
                getMark(PetriNetFactory.P26),
                getInFlightRequestsCount(),
                avgQueueLength,
                totalEvents
        );
    }

    private void executeExits(double t, EventLogger logger) {
        for (BroadcastPetriT tr : singleTimedTransitions) {
            int exited = tr.actOutAt(places, t, SimulationConfig.EPS);
            if (exited > 0) {
                totalEvents += exited;
                if (logger != null) {
                    logger.log(t, tr.getName() + " OUT", this);
                }
            }
        }

        int t9Exited = t9Transition.actOutAt(places, t, SimulationConfig.EPS);
        for (int i = 0; i < t9Exited; i++) {
            totalEvents++;
            if (logger != null) {
                logger.log(t, t9Transition.getName() + " OUT", this);
            }
        }
    }

    private void executePriorityEntries(double t, EventLogger logger) {
        while (true) {
            boolean fired = false;
            for (BroadcastPetriT tr : priorityOrderedTransitions) {
                if (!tr.condition(places)) {
                    continue;
                }

                switch (tr.getKind()) {
                    case IMMEDIATE -> handleImmediateTransition(tr, t, logger);
                    case SINGLE_TIMED -> {
                        tr.actIn(places, t);
                        if (tr == transitions[PetriNetFactory.T13]
                                || tr == transitions[PetriNetFactory.T16]) {
                            double tZal = Math.max(0.0, tKinPauzy - t);
                            dFakt = Math.min(tr.getLastGeneratedDelay(), tZal);
                        }
                        if (logger != null) {
                            logger.log(t, tr.getName() + " IN", this);
                        }
                    }
                    case MULTI_TIMED -> {
                        tr.actIn(places, t);
                        if (logger != null) {
                            logger.log(t, tr.getName() + " IN", this);
                        }
                    }
                }

                totalEvents++;
                fired = true;
                break;
            }

            if (!fired) {
                break;
            }
        }
    }

    private void handleImmediateTransition(BroadcastPetriT tr, double t, EventLogger logger) {
        tr.fireImmediate(places);

        if (tr == transitions[PetriNetFactory.T2]) {
            tKinPauzy = t + config.tP();
        } else if (statsActive) {
            if (tr == transitions[PetriNetFactory.T14]) {
                revenueR += config.cRekl() * dFakt;
            } else if (tr == transitions[PetriNetFactory.T15]) {
                revenueR += (1.0 - config.deltaChast()) * config.cRekl() * dFakt;
            } else if (tr == transitions[PetriNetFactory.T17]) {
                revenueR += (1.0 - config.deltaCherg()) * config.cRekl() * dFakt;
            } else if (tr == transitions[PetriNetFactory.T18]) {
                revenueR += (1.0 - config.deltaChast()) * (1.0 - config.deltaCherg()) * config.cRekl() * dFakt;
            }
        }

        if (logger != null) {
            logger.log(t, tr.getName(), this);
        }
    }

    public void resetStatistics() {
        revenueR = 0.0;
        accumulatedPauseTime = 0.0;
        integratedQueueArea = 0.0;
        places[PetriNetFactory.P7].setMark(0);
        places[PetriNetFactory.P11].setMark(0);
        places[PetriNetFactory.P16].setMark(0);
        places[PetriNetFactory.P23].setMark(0);
        places[PetriNetFactory.P24].setMark(0);
        places[PetriNetFactory.P25].setMark(0);
        places[PetriNetFactory.P26].setMark(0);
    }

    public int getMark(int placeIndex) {
        return places[placeIndex].getMark();
    }

    public int getPlaceCount() {
        return places.length;
    }

    public int getInFlightRequestsCount() {
        return places[PetriNetFactory.P10].getMark()
                + places[PetriNetFactory.P19].getMark()
                + places[PetriNetFactory.P20].getMark()
                + places[PetriNetFactory.P21].getMark()
                + places[PetriNetFactory.P22].getMark()
                + transitions[PetriNetFactory.T13].getBuffer()
                + transitions[PetriNetFactory.T16].getBuffer();
    }

    public double getDFakt() {
        return dFakt;
    }

    public double getRevenueR() {
        return revenueR;
    }

    public double getAccumulatedPauseTime() {
        return accumulatedPauseTime;
    }

    public double getIntegratedQueueArea() {
        return integratedQueueArea;
    }

    public boolean isStatsActive() {
        return statsActive;
    }

    public long getTotalEvents() {
        return totalEvents;
    }
}
