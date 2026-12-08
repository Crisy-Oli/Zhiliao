package com.zhihu.android.net.converter;

import com.fasterxml.jackson.databind.ObjectReader;

/** Simulates the 11.18.0 Jackson response converter. */
public class b {
    private final ObjectReader reader = new ObjectReader();
    public Object convert(Object input) { return input; }
}
