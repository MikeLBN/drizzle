// Drizzle, GPL v2. A Java version of Rainmeter's MathParser (Copyright Rainmeter Team, GNU GPL v2),
// which is based on ccalc 0.5.1 by Walery Studennikov.
package app.drizzle.engine;

/** Rainmeter's formulas, with its own order of operations. */
public final class Formula {
    private Formula() {}

    public static final class Bad extends Exception {
        Bad(String m) { super(m, null, false, false); }
    }

    /** Gives the value of a name in a formula, or null when it isn't known. */
    public interface Names { Double value(String name); }

    private static final int OPEN = 0, COND = 1, NE = 2, GE = 3, LE = 4, AND = 5, OR = 6, EQ = 7, GT = 8, LT = 9, ELSE = 10, COMMA = 11,
            ADD = 12, SUB = 13, MUL = 14, DIV = 15, MOD = 16, SHL = 17, SHR = 18, POW = 19, XOR = 20, NOT = 21, BAND = 22, BOR = 23,
            ONE = 24, MANY = 25, CLOSE = 26;
    private static final int[] PRIORITY = {0, 1, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 3, 3, 4, 4, 4, 5, 5, 5, 5, 5, 5, 5, 6, 6, 0};
    private static final String ONE_ARG = " atan cos sin tan abs exp ln log sqrt frac trunc floor ceil asin acos rad deg sgn neg ", MANY_ARGS = " atan2 round min max clamp ";

    private static final class Op {
        final int type, top; final String func;
        Op(int type, String func, int top) { this.type = type; this.func = func; this.top = top; }
    }

    private static final class Run {
        final Op[] ops = new Op[96]; final double[] nums = new double[64];
        int op = 0, num = -1, afterOpen = 2;
        Run() { ops[0] = new Op(OPEN, null, 0); }
    }

    /** A formula in an option: brackets have to match. */
    public static double checked(String s, Names names) throws Bad {
        int b = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == '(') b++; else if (s.charAt(i) == ')') b--;
        if (b != 0) throw new Bad("Unmatched brackets");
        return eval(s, names);
    }

    public static double eval(String s, Names names) throws Bad {
        if (s.isEmpty()) return 0;
        Run r = new Run();
        int i = 0, n = s.length();
        int last = -1;       // the operator just before, or -1
        while (true) {
            if (r.op >= 93 || r.num >= 61) throw new Bad("Formula too long");
            while (i < n && (s.charAt(i) == ' ' || s.charAt(i) == '\t' || s.charAt(i) == '\n')) i++;
            r.afterOpen--;
            if (i >= n) {
                toOpen(r);
                if (r.op != -1 || r.num != 0) throw new Bad("Syntax error");
                return r.nums[0];
            }
            char c = s.charAt(i);
            // after another operator a minus belongs to the number
            boolean minusNumber = c == '-' && last >= 0 && last != OPEN && last != CLOSE;
            if (Text.isDigit(c) || minusNumber) {
                int[] end = {i};
                r.nums[++r.num] = number(s, i, end);
                if (end[0] == i) throw new Bad("Syntax error");
                i = end[0];
                last = -1;
                continue;
            }
            if (isSymbol(c)) {
                char d = i + 1 < n ? s.charAt(i + 1) : 0;
                int type = operator(c, d);
                i += type == POW || type == AND || type == OR || type == SHR || type == GE || type == NE || type == SHL || type == LE ? 2 : 1;
                last = type;
                if (type == OPEN) { r.ops[++r.op] = new Op(OPEN, null, 0); r.afterOpen = 2; continue; }
                if (type == CLOSE) { toOpen(r); if (r.op < 0) throw new Bad("Unmatched brackets"); continue; }
                if (type == COMMA) {
                    toOpen(r);
                    if (r.op < 0 || r.ops[r.op].type != MANY) throw new Bad("Syntax error");
                    r.ops[++r.op] = new Op(OPEN, null, 0); r.afterOpen = 2;
                    continue;
                }
                if (type == ADD && r.afterOpen >= 1) continue;
                if (type == SUB && r.afterOpen >= 1) { r.ops[++r.op] = new Op(ONE, "neg", 0); continue; }
                if (type == COND || type == ELSE) r.afterOpen = 2;
                while (r.op >= 0 && PRIORITY[type] <= PRIORITY[r.ops[r.op].type]) calc(r);
                r.ops[++r.op] = new Op(type, null, 0);
                continue;
            }
            if (c < 33 || c == 127) throw new Bad("Syntax error");
            int start = i;
            while (i < n && s.charAt(i) > 32 && !isSymbol(s.charAt(i)) && s.charAt(i) != '-') i++;
            String name = s.substring(start, i), l = Text.low(name);
            last = -1;
            if (l.equals("e")) r.nums[++r.num] = Math.E;
            else if (l.equals("pi")) r.nums[++r.num] = Math.PI;
            else if (MANY_ARGS.contains(" " + l + " ")) r.ops[++r.op] = new Op(MANY, l, r.num);
            else if (ONE_ARG.contains(" " + l + " ")) r.ops[++r.op] = new Op(ONE, l, 0);
            else {
                Double v = names == null ? null : names.value(name);
                if (v == null) throw new Bad("\"" + name + "\" is unknown");
                r.nums[++r.num] = v;
            }
        }
    }

    static boolean isSymbol(char c) { return "+/*~()<>%,?:=&|^-".indexOf(c) >= 0; }

    /** For Random in Calc: does the character end a name? */
    static boolean ends(char c) { return isSymbol(c) || c == ' ' || c == '\t' || c == '\n'; }

    private static int operator(char c, char d) throws Bad {
        switch (c) {
            case '(': return OPEN;
            case ')': return CLOSE;
            case '+': return ADD;
            case '-': return SUB;
            case '*': return d == '*' ? POW : MUL;
            case '/': return DIV;
            case '%': return MOD;
            case '^': return XOR;
            case '~': return NOT;
            case '&': return d == '&' ? AND : BAND;
            case '|': return d == '|' ? OR : BOR;
            case '=': return EQ;
            case '>': return d == '>' ? SHR : d == '=' ? GE : GT;
            case '<': return d == '>' ? NE : d == '<' ? SHL : d == '=' ? LE : LT;
            case '?': return COND;
            case ':': return ELSE;
            case ',': return COMMA;
        }
        throw new Bad("Syntax error");
    }

    private static double number(String s, int at, int[] end) {
        int i = at, n = s.length();
        if (s.charAt(i) == '0' && i + 1 < n) {
            int base = s.charAt(i + 1) == 'x' ? 16 : s.charAt(i + 1) == 'o' ? 8 : s.charAt(i + 1) == 'b' ? 2 : 0;
            if (base > 0) {
                int j = i + 2;
                long v = 0;
                while (j < n && Character.digit(s.charAt(j), base) >= 0) v = v * base + Character.digit(s.charAt(j++), base);
                end[0] = j;
                return v;
            }
        }
        if (s.charAt(i) == '-') i++;
        int digits = i;
        while (i < n && Text.isDigit(s.charAt(i))) i++;
        if (i < n && s.charAt(i) == '.') { i++; while (i < n && Text.isDigit(s.charAt(i))) i++; }
        if (i == digits) return 0;
        if (i < n && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
            int j = i + 1;
            if (j < n && (s.charAt(j) == '-' || s.charAt(j) == '+')) j++;
            int k = j;
            while (k < n && Text.isDigit(s.charAt(k))) k++;
            if (k > j) i = k;
        }
        end[0] = i;
        return Text.number(s.substring(at, i), 0);
    }

    private static void toOpen(Run r) throws Bad {
        while (r.op >= 0 && r.ops[r.op].type != OPEN) calc(r);
        if (r.op < 0) throw new Bad("Unmatched brackets");
        r.op--;
    }

    private static double pop(Run r) throws Bad {
        if (r.num < 0) throw new Bad("Extra operation");
        return r.nums[r.num--];
    }

    private static void calc(Run r) throws Bad {
        Op o = r.ops[r.op--];
        if (o.type == COND) return;
        if (o.type == MANY) {
            int count = r.num - o.top;
            r.num = o.top;
            double v = many(o.func, count, r.nums, o.top + 1);
            r.nums[++r.num] = v;
            return;
        }
        double b = pop(r), v;
        if (o.type == NOT) v = ~(long) b;
        else if (o.type == ONE) v = one(o.func, b);
        else {
            double a = pop(r);
            switch (o.type) {
                case SHL: v = (long) a << (long) b; break;
                case SHR: v = (long) a >> (long) b; break;
                case POW: v = Math.pow(a, b); break;
                case NE: v = a != b ? 1 : 0; break;
                case GE: v = a >= b ? 1 : 0; break;
                case LE: v = a <= b ? 1 : 0; break;
                case AND: v = a != 0 && b != 0 ? 1 : 0; break;
                case OR: v = a != 0 || b != 0 ? 1 : 0; break;
                case EQ: v = a == b ? 1 : 0; break;
                case GT: v = a > b ? 1 : 0; break;
                case LT: v = a < b ? 1 : 0; break;
                case ADD: v = a + b; break;
                case SUB: v = a - b; break;
                case MUL: v = a * b; break;
                case DIV: if (b == 0) throw new Bad("Division by 0"); v = a / b; break;
                case MOD: v = a % b; break;
                case XOR: v = (long) a ^ (long) b; break;
                case BAND: v = (long) a & (long) b; break;
                case BOR: v = (long) a | (long) b; break;
                case ELSE:
                    if (r.op < 0 || r.ops[r.op--].type != COND) throw new Bad("Logical expression error");
                    v = pop(r) != 0 ? a : b;
                    break;
                default: throw new Bad("Syntax error");
            }
        }
        r.nums[++r.num] = v;
    }

    private static double one(String f, double x) {
        switch (f) {
            case "atan": return Math.atan(x);
            case "cos": return Math.cos(x);
            case "sin": return Math.sin(x);
            case "tan": return Math.tan(x);
            case "abs": return Math.abs(x);
            case "exp": return Math.exp(x);
            case "ln": return Math.log(x);
            case "log": return Math.log10(x);
            case "sqrt": return Math.sqrt(x);
            case "frac": return x - (x < 0 ? Math.ceil(x) : Math.floor(x));
            case "trunc": return x < 0 ? Math.ceil(x) : Math.floor(x);
            case "floor": return Math.floor(x);
            case "ceil": return Math.ceil(x);
            case "asin": return Math.asin(x);
            case "acos": return Math.acos(x);
            case "rad": return x / 180 * Math.PI;
            case "deg": return x * (180 / Math.PI);
            case "sgn": return Math.signum(x);
            default: return -x;
        }
    }

    private static double many(String f, int count, double[] a, int at) throws Bad {
        switch (f) {
            case "atan2": if (count == 2) return Math.atan2(a[at], a[at + 1]); break;
            case "min": if (count == 2) return Math.min(a[at], a[at + 1]); break;
            case "max": if (count == 2) return Math.max(a[at], a[at + 1]); break;
            case "clamp": if (count == 3) return a[at] < a[at + 1] ? a[at + 1] : Math.min(a[at], a[at + 2]); break;
            case "round":
                if (count == 1 || count == 2) {
                    int sharp = count == 2 ? (int) a[at + 1] : 0;
                    double k = Math.pow(sharp < 0 ? 0.1 : 10, Math.abs(sharp)), x = a[at] * k;
                    return (x >= 0 ? Math.floor(x + 0.5) : Math.ceil(x - 0.5)) / k;
                }
        }
        throw new Bad("Invalid function parameter count");
    }
}
