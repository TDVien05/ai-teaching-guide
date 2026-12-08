package com.aistudyguide.dto.response;

import java.util.List;

/** Text read from a teacher's file, to be reviewed before publishing. The file itself is not kept. */
public record DraftTextResponse(String text, List<String> warnings) {
}
