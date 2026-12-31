package rqsleditor;

import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

final class Search {
  static final int MAX = 100_000;

  private int[] starts = new int[64], ends = new int[64];
  private int count;
  private int current = -1;
  private Pattern pattern;
  String error;
  boolean truncated;

  int count() {
    return count;
  }

  int start(int k) {
    return starts[k];
  }

  int end(int k) {
    return ends[k];
  }

  int current() {
    return current;
  }

  void setCurrent(int k) {
    current = (k >= 0 && k < count) ? k : -1;
  }

  Pattern pattern() {
    return pattern;
  }

  Pattern compile(String query, boolean matchCase, boolean word, boolean regex) {
    error = null;
    if (query == null || query.isEmpty()) return null;
    String q = regex ? query : Pattern.quote(query);
    if (word) q = "(?<![\\p{L}\\p{N}_])(?:" + q + ")(?![\\p{L}\\p{N}_])";
    int flags = matchCase ? 0 : (Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    try {
      return Pattern.compile(q, flags | Pattern.MULTILINE);
    } catch (PatternSyntaxException e) {
      error = e.getDescription();
      return null;
    }
  }

  void find(Pattern p, CharSequence text) {
    pattern = p;
    count = 0;
    truncated = false;
    int oldCurrent = current;
    current = -1;
    if (p == null) return;
    Matcher m = p.matcher(text);
    int from = 0;
    while (from <= text.length() && m.find(from)) {
      int s = m.start(), e = m.end();
      if (count == MAX) {
        truncated = true;
        break;
      }
      if (count == starts.length) {
        starts = Arrays.copyOf(starts, count * 2);
        ends = Arrays.copyOf(ends, count * 2);
      }
      starts[count] = s;
      ends[count] = e;
      count++;
      from = e > s ? e : e + 1;
    }
    if (starts.length > 4096 && count < starts.length / 4) {
      starts = Arrays.copyOf(starts, Math.max(64, count));
      ends = Arrays.copyOf(ends, Math.max(64, count));
    }
    if (oldCurrent >= 0 && count > 0) current = Math.min(oldCurrent, count - 1);
  }

  int firstEndingAfter(int pos) {
    int lo = 0, hi = count;
    while (lo < hi) {
      int mid = (lo + hi) >>> 1;
      if (ends[mid] <= pos) lo = mid + 1;
      else hi = mid;
    }
    return lo;
  }

  int nextFrom(int pos) {
    if (count == 0) return -1;
    int lo = 0, hi = count;
    while (lo < hi) {
      int mid = (lo + hi) >>> 1;
      if (starts[mid] < pos) lo = mid + 1;
      else hi = mid;
    }
    return lo < count ? lo : 0;
  }

  int previousFrom(int pos) {
    if (count == 0) return -1;
    int lo = 0, hi = count;
    while (lo < hi) {
      int mid = (lo + hi) >>> 1;
      if (starts[mid] < pos) lo = mid + 1;
      else hi = mid;
    }
    return lo - 1 >= 0 ? lo - 1 : count - 1;
  }

  int matchMeeting(int from, int to) {
    int k = firstEndingAfter(from);
    return k < count && starts[k] < Math.max(to, from + 1) ? k : -1;
  }

  void clear() {
    count = 0;
    current = -1;
    pattern = null;
    error = null;
    truncated = false;
    if (starts.length > 4096) {
      starts = new int[64];
      ends = new int[64];
    }
  }
}
