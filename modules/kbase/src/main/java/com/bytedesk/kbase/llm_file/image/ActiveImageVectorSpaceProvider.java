package com.bytedesk.kbase.llm_file.image;

import java.util.Optional;

/** Provides the active image vector space without making kbase depend on the AI module. */
public interface ActiveImageVectorSpaceProvider {

    Optional<ActiveImageVectorSpace> findActiveImageVectorSpace();

    record ActiveImageVectorSpace(String settingsUid, String spaceTag) {
    }
}
