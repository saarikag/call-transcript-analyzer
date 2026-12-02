import java.util.*;
import java.util.regex.*;

/**
 * CallTranscriptAnalyzer: scores what a 911 caller says against a weighted
 * medical-keyword lexicon and recommends a dispatch severity.
 *
 * Run (Java 21+):  java CallTranscriptAnalyzer.java [transcript.txt]
 * With no argument it analyzes a built-in sample transcript.
 */
public class CallTranscriptAnalyzer {
    static final String SAMPLE = """
        Dispatcher: 911, what's the address of your emergency?
        Caller: 123 Main Street, Apartment 4B! Please hurry, my friend collapsed!
        Dispatcher: Okay, I have 123 Main Street, Apartment 4B.
        Can you confirm the phone number you're calling from in case we get disconnected?
        """;

    public static void main(String[] args) throws Exception {
        String transcript = args.length > 0
            ? java.nio.file.Files.readString(java.nio.file.Path.of(args[0]))
            : SAMPLE;
        var analyzer = new TranscriptAnalyzer(new UploadedData().getData());
        System.out.println(analyzer.analyze(transcript));
    }
}

/**
 * Words that never score on their own, even if they appear in UploadedData.
 * Multi-word phrases (e.g. "feeling better") still match even if they contain a stop word.
 */
final class StopWords {
    private StopWords() {}
    public static final Set<String> WORDS = Set.copyOf(List.of(
        "a", "about", "above", "after", "again", "against", "all", "am", "an", "and", "any", "are", "aren't", "as",
        "at", "be", "because", "been", "before", "being", "below", "between", "both", "but", "by", "can", "can't", "cannot",
        "could", "couldn't", "did", "didn't", "do", "does", "doesn't", "doing", "don't", "down", "during", "each", "few",
        "for", "from", "further", "had", "hadn't", "has", "hasn't", "have", "haven't", "having", "he", "he'd", "he'll", "he's",
        "her", "here", "here's", "hers", "herself", "him", "himself", "his", "how", "how's", "i", "i'd", "i'll", "i'm", "i've",
        "if", "in", "into", "is", "isn't", "it", "it's", "its", "itself", "let's", "me", "more", "most", "mustn't", "my",
        "myself", "no", "nor", "not", "of", "off", "on", "once", "only", "or", "other", "ought", "our", "ours", "ourselves",
        "out", "over", "own", "same", "shall", "shan't", "she", "she'd", "she'll", "she's", "should", "shouldn't", "so", "some",
        "such", "than", "that", "that's", "the", "their", "theirs", "them", "themselves", "then", "there", "there's", "these",
        "they", "they'd", "they'll", "they're", "they've", "this", "those", "through", "to", "too", "under", "until", "up",
        "very", "was", "wasn't", "we", "we'd", "we'll", "we're", "we've", "were", "weren't", "what", "what's", "when", "when's",
        "where", "where's", "which", "while", "who", "who's", "whom", "why", "why's", "with", "won't", "would", "wouldn't",
        "you", "you'd", "you'll", "you're", "you've", "your", "yours", "yourself", "yourselves",
        // Medical-specific stop words
        "main", "fountain", "house", "road", "call", "tell", "says",
        "ask", "time", "ago", "minutes", "seconds", "hours", "today", "yesterday", "now", "later", "soon", "wait", "waiting",
        "help", "calling", "said", "asked", "responded", "answer", "respond"
    ));
    public static boolean isStopWord(String word) {
        return WORDS.contains(word.toLowerCase(Locale.ROOT));
    }
}

/** The word -> sentiment-value dataset. Lower scores are more severe. */
class UploadedData {
    private String[][] data = {
        //    Emergency & Critical Conditions (Negative)
        {"Dead", "-10"},
        {"Dying", "-10"},
        {"Breathing", "7"},
        {"Not", "1"},
        {"Unresponsive", "1"},
        {"Heart", "1"},
        {"Attack", "1"},
        {"Stroke", "1"},
        {"Bleeding", "2"},
        {"Out", "1"},
        {"Choking", "1"},
        {"Overdose", "1"},
        {"Unconscious", "1"},
        {"No", "1"},
        {"Pulse", "6"},
        {"Drowning", "1"},
        {"Collapsed", "1"},
        {"Electrocution", "1"},
        {"Severe", "2"},
        {"Burns", "3"},
        {"Amputation", "1"},
        {"Cardiac", "1"},
        {"Arrest", "1"},
        {"Shock", "1"},
        {"Sepsis", "1"},
        {"Trauma", "1"},
        {"Hemorrhage", "1"},
        {"Gunshot", "1"},
        {"Wound", "1"},
        {"Stab", "1"},
        {"Respiratory", "1"},
        {"Failure", "1"},
        {"Allergic", "2"},
        {"Reaction", "3"},
        {"Coma", "1"},
        {"Poisoned", "1"},
        {"Seizure", "2"},
        {"Drug", "2"},
        {"Diabetic", "2"},
        {"Anaphylaxis", "2"},
        {"Dehydration", "2"},
        {"Organ", "2"},
        {"Head", "2"},
        {"Injury", "3"},
        {"Internal", "2"},
        {"Fainting", "3"},
        {"Chest", "3"},
        {"Pain", "3"},
        {"Difficulty", "3"},
        {"Trouble", "3"},
        {"Car", "3"},
        {"Accident", "3"},
        {"Dizzy", "3"},
        {"Weakness", "3"},
        {"Fever", "3"},
        {"Confused", "3"},
        {"Slurred", "2"},
        {"Speech", "2"},
        {"Nauseous", "3"},
        {"Vomiting", "3"},
        {"Blood", "3"},
        {"Broken", "3"},
        {"Bone", "3"},
        {"Fracture", "3"},
        {"Dislocation", "3"},
        {"Crushed", "3"},
        {"Limb", "3"},
        {"Paralysis", "3"},
        {"Intoxicated", "3"},
        {"Panic", "3"},
        {"Forgot", "-1"},
        {"Sprain", "4"},
        {"Bruising", "4"},
        {"Concussion", "4"},
        {"Minor", "4"},
        {"Coughing", "4"},
        {"Hyperventilating", "3"},
        {"Suffering", "2"},
        {"Hurting", "3"},
        {"Scared", "3"},
        {"Frightened", "3"},
        {"Worried", "3"},
        {"Crying", "3"},
        {"Distressed", "3"},
        {"Struggling", "3"},
        {"Shaking", "3"},
        {"Trembling", "3"},
        {"Sweating", "3"},
        {"Nervous", "4"},
        {"Lightheaded", "4"},
        {"Overwhelmed", "4"},
        {"Unconscious", "1"},
        {"Not breathing", "1"},
        {"Stroke", "1"},
        {"Seizure", "2"},
        {"Diabetes", "3"},
        {"Breathing", "5"},
        {"Panic", "3"},
        {"Stable", "8"},
        {"Recovering", "10"},
        //    Abilities & Functions (Positive)
        {"Conscious", "6"},
        {"Moving", "5"},
        {"Able", "5"},
        {"Talking", "6"},
        {"Awake", "6"},
        {"Hearing", "7"},
        {"Stable", "8"},
        {"Recovering", "10"},
        {"Improving", "9"},
        {"Normal", "9"},
        {"Safe", "10"},
        {"Healthy", "10"},
        {"Feeling Better", "9"},
        //    Positive Emotional & Encouraging Words
        {"Hopeful", "8"},
        {"Reassured", "8"},
        {"Calm", "8"},
        {"Confident", "8"},
        {"Happy", "9"},
        {"Excited", "9"},
        {"Comforted", "9"},
        {"Relieved", "9"},
        {"Grateful", "9"},
        {"Courageous", "9"},
        {"Strong", "9"},
        {"Determined", "9"},
        {"Love", "10"},
        {"Compassion", "10"},
        {"Supportive", "10"},
        {"Encouraging", "10"},
        //    Emergency & Medical Support Terms
        {"Help", "3"},
        {"Arrived", "10"},
        {"Treatment", "7"},
        {"Successful", "10"},
        {"Discharged", "10"},
        {"Alive", "10"},
        {"Condition", "10"},
        {"Emergency", "1"},
        {"Urgent", "2"},
        {"Critical", "1"},
        {"Immediate", "2"},
        {"Transport", "4"},
        {"Hospital", "5"},
        {"Paramedics", "6"},
        {"Medical", "5"},
        {"Responders", "6"},
        {"Medication", "7"},
        {"EpiPen", "3"},
        {"Inhaler", "3"},
        {"Oxygen", "3"},
        //    Time References & Stability Indicators
        {"History", "5"},
        {"High", "3"},
        {"Risk", "3"},
        {"Chronic", "4"},
        {"Past", "5"},
        {"Recent", "5"},
        {"Now", "5"},
        {"Later", "5"},
        {"Soon", "5"},
        {"Waiting", "4"},
        {"Time", "4"},
        {"Frightened", "3"},
        {"Pale", "3"},
        {"Sweaty", "3"},
        {"Tired", "4"},
        {"Lifeless", "1"},
        {"Consciousness", "6"},
        {"Coordination", "6"},
        {"Recovering", "10"}
    };
    // Default constructor
    public UploadedData() {}
    // Constructor that allows setting custom data
    public UploadedData(String[][] data) {
        this.data = data;
    }
    public String[][] getData() {
        return data;
    }
}

/** How a transcript word was matched to a dataset term. */
enum MatchType { EXACT, PHRASE, FUZZY }
/** One scored hit. Urgent terms count twice toward the average. */
record Match(String term, int score, String heard, MatchType type, boolean urgent) {
    public int weight() { return urgent ? 2 : 1; }
    @Override public String toString() {
        String how = switch (type) {
            case EXACT  -> "exact";
            case PHRASE -> "phrase";
            case FUZZY  -> "typo of \"" + heard + "\"";
        };
        return "%-16s score %3d   (%s%s)".formatted(term, score, how, urgent ? ", urgent x2" : "");
    }
}
/** Lower average = more severe. Cutoffs and messages are the same as the original classifySeverity/determineResponse. */
enum Severity {
    CRITICAL(2,
        "CRITICAL / LIFE-THREATENING: Immediate hospital transport required.",
        "Immediate transport to the hospital: Patient is unresponsive, not breathing, or has critical symptoms."),
    URGENT(3,
        "URGENT: Immediate paramedic dispatch required for critical care. Possible transport due to lack of medication or worsening symptoms.",
        "Immediate paramedic dispatch: Patient is in critical condition and requires urgent care."),
    SEVERE(5,
        "SEVERE / IMMEDIATE ATTENTION: Emergency paramedic dispatch required for on-site care. Transport to hospital will likely be required due to worsening symptoms.",
        "Urgent paramedic dispatch: Patient is in severe distress but can receive initial care on-site."),
    MODERATE(8,
        "MODERATE: Medical assistance required on-site. Transport only if patient worsens.",
        "On-site paramedic care: Stabilization is possible. Transport only if symptoms worsen."),
    NON_URGENT(Double.POSITIVE_INFINITY,
        "NON-URGENT / MINOR: Provide medical advice over the phone. No transport necessary.",
        "Non-emergency: Provide guidance over the phone. No transport required."),
    /** No scored words at all: don't guess, flag for a human. */
    NEEDS_REVIEW(Double.NaN,
        "NO SCORED WORDS: Transcript needs human review.",
        "Dispatcher judgment required: no keywords from the dataset were found.");
    public final double maxAverage;
    public final String action;
    public final String response;
    Severity(double maxAverage, String action, String response) {
        this.maxAverage = maxAverage;
        this.action = action;
        this.response = response;
    }
    public static Severity fromAverage(double average) {
        for (Severity s : values()) {
            if (average <= s.maxAverage) return s;   // NaN cutoffs never match, so NEEDS_REVIEW is skipped
        }
        return NON_URGENT;
    }
}
/** The full result of one analysis. Printing it gives a readable report. */
record Analysis(String analyzedText, List<Match> matches, int total, int weightedCount,
                double average, Severity severity) {
    @Override public String toString() {
        var sb = new StringBuilder();
        sb.append("Analyzed (caller) text:\n  ").append(analyzedText.strip().replaceAll("\\s+", " ")).append("\n\n");
        sb.append("Matches:\n");
        if (matches.isEmpty()) sb.append("  (none)\n");
        matches.forEach(m -> sb.append("  ").append(m).append('\n'));
        sb.append("""
            Total score:     %d   (weighted matches: %d)
            Average:         %s
            Final Action:    %s
            EMS Response:    %s
            """.formatted(total, weightedCount,
                          Double.isNaN(average) ? "n/a" : "%.2f".formatted(average),
                          severity.action, severity.response));
        return sb.toString();
    }
}

final class TranscriptAnalyzer {
    private static final Pattern WORD    = Pattern.compile("\\p{L}+(?:['’]\\p{L}+)*");
    private static final Pattern SPEAKER = Pattern.compile("\\b(Dispatcher|Caller)\\s*:", Pattern.CASE_INSENSITIVE);
    /** High-priority terms (from the original urgentWords list). They count twice toward the average. */
    private static final Set<String> URGENT = Set.of("unconscious", "attack", "no pulse", "chest pain", "seizure", "stroke");
    /** Shorter words are too easy to confuse (head/dead, pain/pale), so they must match exactly. */
    private static final int MIN_FUZZY_LENGTH = 5;
    private final Map<String, Integer> lexicon;
    private final int maxPhraseWords;
    private final boolean callerOnly;
    public TranscriptAnalyzer(String[][] data) { this(data, true); }
    public TranscriptAnalyzer(String[][] data, boolean callerOnly) {
        this.lexicon = buildLexicon(data);
        this.maxPhraseWords = lexicon.keySet().stream().mapToInt(t -> t.split(" ").length).max().orElse(1);
        this.callerOnly = callerOnly;
    }
    // ---------- public API ----------
    public Analysis analyze(String transcript) {
        String text = callerOnly ? callerText(transcript) : SPEAKER.matcher(transcript).replaceAll(" ");
        List<Match> matches = findMatches(tokenize(text));
        int total  = matches.stream().mapToInt(m -> m.score() * m.weight()).sum();
        int weight = matches.stream().mapToInt(Match::weight).sum();
        double average = weight == 0 ? Double.NaN : (double) total / weight;
        Severity severity = weight == 0 ? Severity.NEEDS_REVIEW : Severity.fromAverage(average);
        return new Analysis(text, matches, total, weight, average, severity);
    }
    // ---------- steps ----------
    /** Turns UploadedData's String[][] into a clean term -> score map. */
    static Map<String, Integer> buildLexicon(String[][] rows) {
        var map = new LinkedHashMap<String, Integer>();
        var duplicates = new ArrayList<String>();
        for (String[] row : rows) {
            String term = String.join(" ", tokenize(row[0]));
            int score = Integer.parseInt(row[1].strip());
            if (map.putIfAbsent(term, score) != null) duplicates.add(term);
        }
        if (!duplicates.isEmpty()) {
            System.out.println("Note: duplicate terms in UploadedData (first value kept): " + duplicates);
        }
        return Collections.unmodifiableMap(map);
    }
    /** Keeps only what the caller said. If there are no speaker labels, returns the whole transcript. */
    static String callerText(String transcript) {
        Matcher m = SPEAKER.matcher(transcript);
        if (!m.find()) return transcript;
        var sb = new StringBuilder();
        String speaker = m.group(1);
        int start = m.end();
        while (m.find()) {
            if (speaker.equalsIgnoreCase("caller")) sb.append(transcript, start, m.start()).append(' ');
            speaker = m.group(1);
            start = m.end();
        }
        if (speaker.equalsIgnoreCase("caller")) sb.append(transcript.substring(start));
        return sb.toString();
    }
    /** "Please hurry—my friend collapsed!" -> [please, hurry, my, friend, collapsed] */
    static List<String> tokenize(String text) {
        return WORD.matcher(text.toLowerCase(Locale.ROOT)).results()
                   .map(r -> r.group().replace('’', '\''))
                   .toList();
    }
    /** Scans left to right, taking the longest match at each position. Each term counts once. */
    List<Match> findMatches(List<String> tokens) {
        var matches = new ArrayList<Match>();
        var seen = new HashSet<String>();
        int i = 0;
        while (i < tokens.size()) {
            Match m = matchAt(tokens, i);
            if (m == null) { i++; continue; }
            if (seen.add(m.term())) matches.add(m);
            i += m.type() == MatchType.PHRASE ? m.term().split(" ").length : 1;
        }
        return matches;
    }
    private Match matchAt(List<String> tokens, int i) {
        // 1) Longest exact phrase or word first ("feeling better" beats "feeling").
        for (int n = Math.min(maxPhraseWords, tokens.size() - i); n >= 1; n--) {
            String phrase = String.join(" ", tokens.subList(i, i + n));
            Integer score = lexicon.get(phrase);
            if (score == null) continue;
            if (n == 1 && StopWords.isStopWord(phrase)) return null;
            return new Match(phrase, score, phrase, n > 1 ? MatchType.PHRASE : MatchType.EXACT, URGENT.contains(phrase));
        }
        // 2) Typo-tolerant fallback: single, longer words only, closest term wins.
        String word = tokens.get(i);
        if (word.length() < MIN_FUZZY_LENGTH || StopWords.isStopWord(word)) return null;
        String best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (String term : lexicon.keySet()) {
            if (term.contains(" ") || term.length() < MIN_FUZZY_LENGTH) continue;
            int allowed = Math.min(word.length(), term.length()) / 3;
            int d = levenshtein(word, term);
            if (d <= allowed && d < bestDistance) { best = term; bestDistance = d; }
        }
        return best == null ? null
             : new Match(best, lexicon.get(best), word, MatchType.FUZZY, URGENT.contains(best));
    }
    /** Edit distance using two rows instead of a full table. */
    static int levenshtein(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] curr = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            curr[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                curr[j] = Math.min(Math.min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev; prev = curr; curr = tmp;
        }
        return prev[b.length()];
    }
}
