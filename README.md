# Call Transcript Analyzer

A Java tool that reads a 911 call transcript, scores what the **caller** says against a weighted medical-keyword lexicon, and recommends a dispatch severity, from *Critical* (immediate hospital transport) to *Non-urgent* (advice over the phone).

## How it works

1. **Caller-only extraction.** `Dispatcher:` / `Caller:` labels are parsed so only the caller's words are scored. The dispatcher's questions ("what's your emergency?") don't skew the result.
2. **Clean tokenization.** A Unicode-aware regex keeps letters only, so `collapsed!` and `hurry—my` become `collapsed`, `hurry`, `my`.
3. **Three-stage matching.**
   - *Longest phrase first*: multi-word terms like `feeling better` beat single words.
   - *Exact words*: an exact hit anywhere in the lexicon always wins over a typo match.
   - *Typo-tolerant fallback*: Levenshtein distance (two-row, O(n) memory) for words of 5+ letters, allowing about one edit per three characters. Short words must match exactly, so `head` is never confused with `dead`.
4. **Stop words.** Common English and call-specific filler words never score on their own.
5. **Weighted scoring.** Urgent terms (`unconscious`, `chest pain`, `no pulse`, `stroke`, `seizure`, `attack`) count **twice** toward a floating-point average. Lower average = more severe.
6. **Severity classification.** A single `Severity` enum keeps each cutoff together with its action and EMS response:

| Average | Severity | Response |
|---|---|---|
| ≤ 2 | CRITICAL | Immediate hospital transport |
| ≤ 3 | URGENT | Immediate paramedic dispatch |
| ≤ 5 | SEVERE | Urgent paramedic dispatch, on-site care |
| ≤ 8 | MODERATE | On-site care, transport only if worse |
| > 8 | NON-URGENT | Guidance over the phone |
| no matches | NEEDS REVIEW | Flagged for a human dispatcher |

If no words match, the call is flagged for a human dispatcher instead of being classified by default.

## Run it

Requires **Java 21+**. There's no build step:

```bash
java CallTranscriptAnalyzer.java              # built-in sample
java CallTranscriptAnalyzer.java call.txt     # your own transcript
```

Sample output:

```
Analyzed (caller) text:
  123 Main Street, Apartment 4B! Please hurry, my friend collapsed!

Matches:
  collapsed        score   1   (exact)
Total score:     1   (weighted matches: 1)
Average:         1.00
Final Action:    CRITICAL / LIFE-THREATENING: Immediate hospital transport required.
EMS Response:    Immediate transport to the hospital: Patient is unresponsive, not breathing, or has critical symptoms.
```

## Project files

| File | What it is |
|---|---|
| `CallTranscriptAnalyzer.java` | Standalone, runnable source |
| `CallTranscriptAnalyzer.html` | The original Jupyter notebook (Java kernel) exported to HTML, with explanations and outputs |

## Design highlights

- Immutable `record` and `enum` types (`Match`, `MatchType`, `Severity`, `Analysis`)
- The lexicon is built once into an unmodifiable map, and duplicate terms are reported
- Each term counts once per call, so repetition can't inflate the score
- A readable report comes straight from `Analysis.toString()`

## Disclaimer

This is a portfolio and research project. It's a keyword heuristic, not a validated clinical triage system, and it should not be used to make real emergency-dispatch decisions.
