package com.campusmate.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusmate.common.CampusMateException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class PhotoReaderTest {

    private final PhotoReader noKey = new PhotoReader(new ObjectMapper(), "", "https://example.invalid/v1", "vision");
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0, 0, 0, 0, 0, 0, 0, 0};

    @Test
    void acceptsOnlyRealImagesByTheirBytes() {
        assertThat(PhotoReader.mimeOf(JPEG)).isEqualTo("image/jpeg");
        assertThatThrownBy(() -> PhotoReader.mimeOf("subject_code,attended\nCS301,31".getBytes()))
                .isInstanceOf(CampusMateException.class);
    }

    @Test
    void withoutAnAiKeyItSaysSoInsteadOfFaking() {
        assertThatThrownBy(() -> noKey.read(JPEG, "timetable"))
                .isInstanceOf(CampusMateException.class).hasMessageContaining("AI key");
    }

    @Test
    void keepsOnlyTheTemplateColumnsOfAnAllowedType() {
        String ai = """
                {"type":"timetable","rows":[
                  {"weekday":"MONDAY","start":"09:00","end":"10:00","subject_code":"CS301","room":"R204","password":"x"},
                  {"weekday":"","start":"","end":"","subject_code":""}],
                 "notes":"room unclear"}""";
        PhotoReader.PhotoRead r = noKey.parse(ai, null);
        assertThat(r.type()).isEqualTo("timetable");
        assertThat(r.columns()).containsExactly("weekday", "start", "end", "subject_code", "room", "kind");
        assertThat(r.rows()).hasSize(1);
        assertThat(r.rows().get(0)).doesNotContainKey("password").containsEntry("kind", "");
    }

    @Test
    void rejectsUnknownTypesAndEmptyReads() {
        assertThatThrownBy(() -> noKey.parse("{\"type\":\"users\",\"rows\":[{\"a\":1}]}", null))
                .isInstanceOf(CampusMateException.class);
        assertThatThrownBy(() -> noKey.parse("{\"type\":\"timetable\",\"rows\":[]}", null))
                .isInstanceOf(CampusMateException.class);
        assertThatThrownBy(() -> noKey.parse("not json", null)).isInstanceOf(CampusMateException.class);
    }
}
