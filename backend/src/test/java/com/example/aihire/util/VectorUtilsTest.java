package com.example.aihire.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * VectorUtils birim testleri (veritabanı gerektirmez).
 */
class VectorUtilsTest {

    @Test
    @DisplayName("Türkçe yerel ayarda bile ondalık ayraç nokta olarak yazılır")
    void formatsWithDotEvenInTurkishLocale() {
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR")); // Türkçede ondalık ayraç virgüldür
            float[] v = new float[VectorUtils.DIMENSIONS];
            v[0] = 0.5f;
            v[1] = -0.25f;

            String text = VectorUtils.toPgVector(v);

            assertThat(text).startsWith("[0.5000000,-0.2500000,0.0000000");
            assertThat(text).endsWith("]");
            assertThat(text.split(",")).hasSize(VectorUtils.DIMENSIONS);
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    @DisplayName("Normalize edilen vektörün uzunluğu 1 olur, yönü korunur")
    void normalizesToUnitLength() {
        float[] v = new float[VectorUtils.DIMENSIONS];
        v[0] = 3f;
        v[1] = 4f;

        float[] n = VectorUtils.normalize(v);

        assertThat(n[0]).isCloseTo(0.6f, within(1e-6f));
        assertThat(n[1]).isCloseTo(0.8f, within(1e-6f));
        assertThat(v[0]).isEqualTo(3f); // orijinal dizi değişmemeli
    }

    @Test
    @DisplayName("Yanlış boyutlu, boş veya sıfır vektör reddedilir")
    void rejectsInvalidVectors() {
        assertThatThrownBy(() -> VectorUtils.toPgVector(new float[10]))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VectorUtils.toPgVector(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VectorUtils.normalize(new float[VectorUtils.DIMENSIONS]))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
