package edu.cnu.mdi.schrodinger.model;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

/**
 * A potential with what is being looked at in it, as saved in a file.
 *
 * @param title     its name, or empty
 * @param notes     what to do with it, or empty
 * @param potential the potential
 * @param level     the level shown, counting from 1, or 0 to show a trial energy
 * @param energy    the energy tried, used if the level is 0. Above the threshold it is a wave coming in.
 * @param fromRight whether such a wave comes in from the right, if it can
 * @param packet    how a moving wave starts, or null if that is not what the study is about
 */
public record Study(String title, String notes, Potential potential, int level, double energy, boolean fromRight,
        Start packet) {

    public static final int VERSION = 1;
    public static final int LABS = 22;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public Study {
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(notes, "notes");
        Objects.requireNonNull(potential, "potential");
        if (level < 0 || level > 1000) {
            throw new IllegalArgumentException("The level must be from 0 to 1000.");
        }
        if (!Double.isFinite(energy)) {
            throw new IllegalArgumentException("The energy is not a sensible number.");
        }
    }

    public Study(String title, String notes, Potential potential, int level, double energy) {
        this(title, notes, potential, level, energy, false, null);
    }

    /** The same potential, looked at in another way. */
    public Study showing(int newLevel, double newEnergy) {
        return new Study(title, notes, potential, newLevel, newEnergy, fromRight, packet);
    }

    public Study withPotential(Potential newPotential) {
        return new Study(title, notes, newPotential, level, energy, fromRight, packet);
    }

    public Study withSide(boolean right) {
        return new Study(title, notes, potential, level, energy, right, packet);
    }

    public Study withPacket(Start newPacket) {
        return new Study(title, notes, potential, level, energy, fromRight, newPacket);
    }

    /** What a file holds. Fields that are missing stay null. */
    private static final class Data {
        Integer version;
        String title;
        String notes;
        Units units;
        Double mass;
        Boolean leftWall;
        Boolean rightWall;
        List<Double> edges;
        List<Double> levels;
        List<Double> deltas;
        Integer level;
        Double energy;
        Boolean fromRight;
        Moving packet;
    }

    private static final class Moving {
        Double center;
        Double width;
        Boolean mix;
    }

    public String toJson() {
        Data data = new Data();
        data.version = VERSION;
        data.title = title;
        data.notes = notes;
        data.units = potential.units();
        data.mass = potential.mass();
        data.leftWall = potential.leftWall();
        data.rightWall = potential.rightWall();
        data.edges = potential.edges();
        data.levels = potential.levels();
        data.deltas = potential.deltas();
        if (level > 0) {
            data.level = level;
        } else {
            data.energy = energy;
        }
        if (fromRight) {
            data.fromRight = true;
        }
        if (packet != null) {
            data.packet = new Moving();
            data.packet.center = packet.center();
            data.packet.width = packet.width();
            data.packet.mix = packet.mix() ? true : null;
        }
        return GSON.toJson(data) + "\n";
    }

    /** Reads a study, giving the reason in the exception if it cannot. */
    public static Study fromJson(String json) throws IOException {
        try {
            Data d = GSON.fromJson(json, Data.class);
            if (d == null || d.version == null) {
                throw new IOException("This is not a saved potential.");
            }
            if (d.version != VERSION) {
                throw new IOException("This was saved by a newer version of the program.");
            }
            if (d.edges == null || d.levels == null) {
                throw new IOException("The edges or levels are missing.");
            }
            List<Double> deltas = d.deltas;
            if (deltas == null) {
                deltas = new ArrayList<>();
                for (int i = 0; i < d.edges.size(); i++) {
                    deltas.add(0.0);
                }
            }
            if (d.edges.size() > Potential.MAX_EDGES) {
                throw new IOException("There can be at most " + Potential.MAX_EDGES + " edges.");
            }
            Potential potential = new Potential(d.units == null ? Units.ELECTRON : d.units,
                    d.mass == null ? 1 : d.mass, Boolean.TRUE.equals(d.leftWall), Boolean.TRUE.equals(d.rightWall),
                    d.edges, d.levels, deltas);
            int level = d.level != null ? d.level : d.energy == null ? 1 : 0;
            return new Study(Objects.requireNonNullElse(d.title, ""), Objects.requireNonNullElse(d.notes, ""),
                    potential, level, d.energy == null ? 0 : d.energy, Boolean.TRUE.equals(d.fromRight),
                    d.packet == null ? null
                            : new Start(d.packet.center, d.packet.width, Boolean.TRUE.equals(d.packet.mix)));
        } catch (JsonParseException e) {
            throw new IOException("The file is not valid JSON.", e);
        } catch (IllegalArgumentException e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    public static Study read(Path file) throws IOException {
        if (Files.size(file) > 1_000_000) {
            throw new IOException("This is not a saved potential.");
        }
        return fromJson(Files.readString(file));
    }

    public void write(Path file) throws IOException {
        Files.writeString(file, toJson());
    }

    /** One of the labs that come with the program, counting from 1. */
    public static Study lab(int number) {
        String name = "/labs/lab-" + number + ".json";
        try (InputStream in = Study.class.getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException(name + " is missing");
            }
            return fromJson(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException(name + ": " + e.getMessage(), e);
        }
    }
}
