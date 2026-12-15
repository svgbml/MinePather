package io.github.svgbml.minepather.core.io;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * The map history of one server: a folder per day ({@code root/yyyy-MM-dd}) holding the chunks that changed that
 * day, one map file each ({@code c<x>_<z>.json}). Reads the folders afresh on every call. Other folders and files
 * are left alone.
 */
public final class HistoryIndex {
    /** One day of history: how many chunk files, and their bytes. */
    public record Day(LocalDate date, int chunks, long bytes) {}

    private final Path root;
    private final long capBytes;

    public HistoryIndex(Path root, long capBytes) {
        this.root = root;
        this.capBytes = capBytes;
    }

    /** The folder of a day. */
    public Path folder(LocalDate date) {
        return root.resolve(date.toString());
    }

    /** The days saved, oldest first. */
    public List<LocalDate> dates() {
        List<LocalDate> out = new ArrayList<>();
        for (Day d : days()) out.add(d.date());
        return out;
    }

    /** The days saved with their chunk counts and sizes, oldest first. */
    public List<Day> days() {
        List<Day> out = new ArrayList<>();
        if (!Files.isDirectory(root)) return out;
        try (Stream<Path> list = Files.list(root)) {
            for (Path p : list.toList()) {
                if (!Files.isDirectory(p)) continue;
                LocalDate date;
                try {
                    date = LocalDate.parse(p.getFileName().toString());
                } catch (DateTimeParseException e) {
                    continue;
                }
                int chunks = 0;
                long bytes = 0;
                for (Path f : files(p)) {
                    chunks++;
                    bytes += Files.size(f);
                }
                out.add(new Day(date, chunks, bytes));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        out.sort(Comparator.comparing(Day::date));
        return out;
    }

    /** The bytes of all chunk files. */
    public long size() {
        long total = 0;
        for (Day d : days()) total += d.bytes();
        return total;
    }

    /** Deletes whole days, oldest first, until the total is within the cap; never {@code keep}. */
    public void dropOldest(LocalDate keep) {
        List<Day> days = days();
        long total = 0;
        for (Day d : days) total += d.bytes();
        for (Day d : days) {
            if (total <= capBytes) return;
            if (d.date().equals(keep)) continue;
            delete(folder(d.date()));
            total -= d.bytes();
        }
    }

    /** The chunk files ({@code *.json}) of a day, by name. */
    public List<Path> files(LocalDate date) throws IOException {
        return files(folder(date));
    }

    private static List<Path> files(Path dayFolder) throws IOException {
        try (Stream<Path> list = Files.list(dayFolder)) {
            return list.filter(f -> f.getFileName().toString().endsWith(".json") && Files.isRegularFile(f)).sorted().toList();
        }
    }

    private static void delete(Path dir) {
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
