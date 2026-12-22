package com.bytedesk.kbase.kbase.event;

import com.bytedesk.kbase.kbase.KbaseEntity;

public class KbaseDeleteEvent extends AbstractKbaseEvent {

    private static final long serialVersionUID = 1L;

    public KbaseDeleteEvent(Object source, KbaseEntity kbase) {
        super(source, kbase);
    }
}
