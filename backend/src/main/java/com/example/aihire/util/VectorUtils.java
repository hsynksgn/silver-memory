package com.example.aihire.util;

import java.util.Locale;

/**
 * Embedding vektörleriyle ilgili yardımcı metotlar.
 * <p>
 * Native SQL sorgularında vektörler parametre olarak metin biçiminde
 * ({@code "[0.1,0.2,...]"}) gönderilir ve SQL içinde {@code CAST(:param AS vector)}
 * ile pgvector tipine çevrilir. Bu yöntem JDBC sürücüsünün vektör tipini
 * bilmesini gerektirmediği için en taşınabilir yoldur.
 */
public final class VectorUtils {

    /** Tüm embedding'lerin boyutu; veritabanındaki vector(768) kolonlarıyla aynı olmalıdır. */
    public static final int DIMENSIONS = 768;

    private VectorUtils() {
        // Yardımcı sınıf: örneği oluşturulmaz
    }

    /**
     * float dizisini pgvector'ün metin formatına çevirir.
     *
     * @param vector 768 elemanlı vektör
     * @return {@code "[0.1,0.2,...]"} biçiminde metin
     * @throws IllegalArgumentException vektör boşsa veya boyutu yanlışsa
     */
    public static String toPgVector(float[] vector) {
        validateDimensions(vector);
        StringBuilder sb = new StringBuilder(vector.length * 10);
        sb.append('[');
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            // Locale.ROOT: ondalık ayracın her zaman nokta olmasını garanti eder
            // (Türkçe yerel ayarda virgül üretilip SQL'in bozulmasını önler)
            sb.append(String.format(Locale.ROOT, "%.7f", vector[i]));
        }
        sb.append(']');
        return sb.toString();
    }

    /**
     * Vektörü L2 normuna göre normalize eder (uzunluğu 1 olur).
     * Embedding modeli 768 boyuta indirgendiğinde normalizasyon gerekir;
     * aksi halde kosinüs benzerliği sonuçları bozulabilir.
     *
     * @param vector normalize edilecek vektör (değiştirilmez)
     * @return yeni, normalize edilmiş vektör
     * @throws IllegalArgumentException vektörün tüm elemanları sıfırsa
     */
    public static float[] normalize(float[] vector) {
        validateDimensions(vector);
        double sumOfSquares = 0;
        for (float v : vector) {
            sumOfSquares += (double) v * v;
        }
        double norm = Math.sqrt(sumOfSquares);
        if (norm == 0) {
            throw new IllegalArgumentException("Sıfır vektör normalize edilemez");
        }
        float[] result = new float[vector.length];
        for (int i = 0; i < vector.length; i++) {
            result[i] = (float) (vector[i] / norm);
        }
        return result;
    }

    /** Vektörün boş olmadığını ve doğru boyutta olduğunu kontrol eder. */
    private static void validateDimensions(float[] vector) {
        if (vector == null || vector.length != DIMENSIONS) {
            throw new IllegalArgumentException(
                    "Vektör " + DIMENSIONS + " boyutlu olmalıdır, gelen: "
                            + (vector == null ? "null" : vector.length));
        }
    }
}
