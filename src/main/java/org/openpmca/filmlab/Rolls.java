package org.openpmca.filmlab;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Which photo on the card was shot on which film. One line per photo in the app's own storage. No Android here. */
final class Rolls {
    static final class Shot {
        final String path, film;
        final int frame;
        final long size;
        Shot(String path, String film, int frame, long size) {
            this.path = path; this.film = film; this.frame = frame; this.size = size;
        }
    }

    private final File log;
    final List<Shot> shots = new ArrayList<Shot>();
    private final Set<String> known = new HashSet<String>();
    private final Map<String, Long> growing = new HashMap<String, Long>();

    /** exposures recorded on the roll now in the camera */
    private int frame;

    Rolls(File log) {
        this.log = log;
        if (!log.isFile()) return;
        try {
            BufferedReader in = new BufferedReader(new InputStreamReader(new FileInputStream(log), "UTF-8"));
            try {
                for (String line; (line = in.readLine()) != null; ) {
                    String[] f = line.split("\t");
                    if (f.length != 4) continue;
                    try { shots.add(new Shot(f[0], f[1], Integer.parseInt(f[2]), Long.parseLong(f[3]))); }
                    catch (NumberFormatException damaged) { /* a torn line loses that photo's entry only */ }
                }
            } finally { in.close(); }
        } catch (IOException unreadable) { /* the photos are on the card either way */ }
    }

    /** every JPEG under DCIM */
    static List<File> photos(File dcim) {
        List<File> out = new ArrayList<File>();
        File[] dirs = dcim.listFiles();
        if (dirs == null) return out;
        for (File dir : dirs) {
            File[] files = dir.listFiles();
            if (files == null) continue;
            for (File f : files) if (f.getName().toUpperCase(java.util.Locale.US).endsWith(".JPG")) out.add(f);
        }
        java.util.Collections.sort(out);
        return out;
    }

    synchronized void newRoll() { frame = 0; }

    /** what is on the card now was not shot by us */
    synchronized void mark(File dcim) {
        known.clear();
        growing.clear();
        for (File f : photos(dcim)) known.add(f.getPath());
    }

    /**
     * Records JPEGs that appeared since the last mark as this film's next frames; returns how many.
     * A file counts once two sweeps see it at the same size, so it has been written out.
     */
    synchronized int sweep(File dcim, String film) {
        int added = 0;
        for (File f : photos(dcim)) {
            if (known.contains(f.getPath())) continue;       // no stat for the card's older photos
            long size = f.length();
            if (size == 0) continue;
            Long before = growing.put(f.getPath(), size);
            if (before == null || before != size) continue;
            known.add(f.getPath());
            Shot s = new Shot(f.getPath(), film, ++frame, size);
            added++;
            shots.add(s);
            append(s);
        }
        return added;
    }

    /** newest first, leaving out photos since deleted or replaced on the card */
    synchronized List<Shot> onCard() {
        List<Shot> out = new ArrayList<Shot>();
        for (int i = shots.size() - 1; i >= 0; i--) {
            Shot s = shots.get(i);
            File f = new File(s.path);
            // a reformatted card reuses names, so the size has to match too
            if (f.isFile() && f.length() == s.size) out.add(s);
        }
        return out;
    }

    /** how many shots are recorded, to mark where a roll starts */
    synchronized int count() { return shots.size(); }

    /** the shots from the given count on, first frame first, leaving out photos no longer on the card */
    synchronized List<Shot> since(int start) {
        List<Shot> out = new ArrayList<Shot>();
        for (int i = Math.max(0, start); i < shots.size(); i++) {
            Shot s = shots.get(i);
            File f = new File(s.path);
            if (f.isFile() && f.length() == s.size) out.add(s);
        }
        return out;
    }

    private void append(Shot s) {
        try {
            Writer out = new OutputStreamWriter(new FileOutputStream(log, true), "UTF-8");
            try { out.write(s.path + "\t" + s.film + "\t" + s.frame + "\t" + s.size + "\n"); } finally { out.close(); }
        } catch (IOException full) { /* kept in memory for this session */ }
    }
}
