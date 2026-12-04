package com.modsim.coursework;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class EventLogger {
    private static final String HEADER = String.format(
            Locale.US,
            "%-10s | %-46s | %-3s | %-3s | %-3s | %-10s | %-13s | %-12s",
            "Час t, хв", "Перехід / подія", "P2", "P12", "P17", "d_факт, хв", "Дохід R, грн", "Час пауз, хв"
    );

    private final int maxEvents;
    private final List<String> lines = new ArrayList<>();

    public EventLogger(int maxEvents) {
        if (maxEvents <= 0) {
            throw new IllegalArgumentException("maxEvents must be > 0");
        }
        this.maxEvents = maxEvents;
    }

    public boolean canLog() {
        return lines.size() < maxEvents;
    }

    public void log(double t, String eventDescription, BroadcastPetriSim sim) {
        if (!canLog()) {
            return;
        }
        lines.add(String.format(
                Locale.US,
                "%10.4f | %-46s | %3d | %3d | %3d | %10.4f | %13.2f | %12.4f",
                t,
                eventDescription,
                sim.getMark(PetriNetFactory.P2),
                sim.getMark(PetriNetFactory.P12),
                sim.getMark(PetriNetFactory.P17),
                sim.getDFakt(),
                sim.getRevenueR(),
                sim.getAccumulatedPauseTime()
        ));
    }

    public List<String> getLines() {
        return List.copyOf(lines);
    }

    public String formatTable() {
        StringBuilder sb = new StringBuilder();
        sb.append("Протокол подій імітаційної моделі ")
                .append(SimulationConfig.NET_NAME)
                .append(" (перші ")
                .append(lines.size())
                .append(" подій)")
                .append(System.lineSeparator());
        sb.append("-".repeat(HEADER.length())).append(System.lineSeparator());
        sb.append(HEADER).append(System.lineSeparator());
        sb.append("-".repeat(HEADER.length())).append(System.lineSeparator());
        for (String line : lines) {
            sb.append(line).append(System.lineSeparator());
        }
        return sb.toString();
    }

    public void writeToFile(Path path) throws IOException {
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(path, formatTable(), StandardCharsets.UTF_8);
    }
}
