package settingdust.erratum;

import java.util.function.Consumer;

// DFU 6 only counts successful values in its builder. Count input visits instead.
public final class ListIndex {
    private static final ThreadLocal<Integer> INDEX = new ThreadLocal<>();

    private ListIndex() {}

    public static int current() {
        return INDEX.get();
    }

    public static <T> Consumer<T> tracking(Consumer<T> visitor) {
        return new Consumer<>() {
            private int next;

            @Override
            public void accept(T value) {
                Integer outer = INDEX.get();
                INDEX.set(next++);
                try {
                    visitor.accept(value);
                } finally {
                    if (outer == null) INDEX.remove();
                    else INDEX.set(outer);
                }
            }
        };
    }
}
