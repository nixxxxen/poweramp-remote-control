package dev.powerampremote.server;

import com.mocharealm.accompanist.lyrics.core.model.ISyncedLine;
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine;
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable;
import com.mocharealm.accompanist.lyrics.core.parser.EnhancedLrcParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Adapts Accompanist a row at a time; ordinary LRC ordering and offset stay in LrcParser. */
final class EnhancedLrcLine {
    private final String text;
    private final List<LyricsResult.Segment> segments;

    private EnhancedLrcLine(String text, List<LyricsResult.Segment> segments) {
        this.text = text;
        this.segments = segments;
    }

    String text() { return text; }

    private static final String CLOCK = "\\d{1,4}:[0-5]\\d(?:[.:]\\d{1,3})?";
    private static final Pattern ANGLE = Pattern.compile("<(" + CLOCK + ")>");
    private static final Pattern SQUARE = Pattern.compile("\\[(" + CLOCK + ")\\]");

    private static final Pattern VOICE = Pattern.compile("^\\s*v[12]\\s*:\\s*", Pattern.CASE_INSENSITIVE);

    static String stripVoice(String body) { return VOICE.matcher(body).replaceFirst(""); }

    static EnhancedLrcLine parse(String body, long lineStart) {
        body = stripVoice(body);
        Matcher marks = ANGLE.matcher(body);
        if (!marks.find()) {
            marks = SQUARE.matcher(body);
            if (!marks.find()) return new EnhancedLrcLine(body, Collections.emptyList());
        }
        int prefix = marks.start();
        int markers = 0;
        StringBuilder normalized = new StringBuilder(body.length());
        StringBuilder clean = new StringBuilder(body.length());
        int previous = 0;
        do {
            String fragment = body.substring(previous, marks.start());
            clean.append(fragment);
            if (markers != 0) normalized.append(fragment);
            normalized.append('<').append(marks.group(1).replaceFirst(
                    "^([0-9]+:[0-9]{2}):", "$1.")).append('>');
            previous = marks.end();
            markers++;
        } while (marks.find());
        clean.append(body.substring(previous));
        normalized.append(body.substring(previous));
        String text = clean.toString();
        if (markers > LyricsResult.MAX_SEGMENTS_PER_LINE) return new EnhancedLrcLine(text, Collections.emptyList());

        String start = String.format(Locale.ROOT, "[%02d:%02d.%03d]",
                lineStart / 60000, lineStart / 1000 % 60, lineStart % 1000);
        try {
            List<ISyncedLine> lines = EnhancedLrcParser.INSTANCE.parse(Collections.singletonList(start + normalized)).getLines();
            if (lines.size() != 1 || !(lines.get(0) instanceof KaraokeLine line)) {
                return new EnhancedLrcLine(text, Collections.emptyList());
            }
            List<LyricsResult.Segment> segments = new ArrayList<>();
            int cursor = prefix;
            long lastTime = -1;
            for (KaraokeSyllable syllable : line.getSyllables()) {
                String part = syllable.getContent();
                long time = syllable.getStart();
                if (time < lastTime || time < lineStart || time > LyricsResult.MAX_TIMESTAMP_MILLISECONDS
                        || !text.startsWith(part, cursor)) return new EnhancedLrcLine(text, Collections.emptyList());
                int end = cursor + part.length();
                if (!part.trim().isEmpty()) segments.add(new LyricsResult.Segment(time, Math.min(LyricsResult.MAX_TIMESTAMP_MILLISECONDS,
                        syllable.getEnd()), cursor, end));
                cursor = end;
                lastTime = time;
            }
            if (!text.substring(cursor).trim().isEmpty()) return new EnhancedLrcLine(text, Collections.emptyList());
            return new EnhancedLrcLine(text, segments);
        } catch (IllegalArgumentException ex) {
            // Invalid or descending timing must not hide otherwise readable text.
            return new EnhancedLrcLine(text, Collections.emptyList());
        }
    }

    List<LyricsResult.Segment> shiftedSegments(long shift, long lineStart) {
        if (segments.isEmpty()) return segments;
        List<LyricsResult.Segment> result = new ArrayList<>(segments.size());
        for (LyricsResult.Segment segment : segments) {
            long time = Math.max(0, segment.time + shift);
            if (time < lineStart || time > LyricsResult.MAX_TIMESTAMP_MILLISECONDS) return Collections.emptyList();
            result.add(new LyricsResult.Segment(time,
                    Math.max(time, Math.min(LyricsResult.MAX_TIMESTAMP_MILLISECONDS, segment.until + shift)),
                    segment.start, segment.end));
        }
        return result;
    }
}
