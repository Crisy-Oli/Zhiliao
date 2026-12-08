package retrofit2.converter.jackson;

import com.fasterxml.jackson.databind.ObjectReader;

/** Simulates the second 11.18.0 Jackson response converter. */
public class c {
    private final ObjectReader reader = new ObjectReader();
    public Object convert(Object input) { return input; }
}
