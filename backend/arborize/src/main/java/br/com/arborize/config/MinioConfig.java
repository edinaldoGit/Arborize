package br.com.arborize.config;

import io.minio.MinioClient;
import io.minio.S3Base;
import okhttp3.HttpUrl;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.lang.reflect.Field;

@Configuration
public class MinioConfig {

    @Value("${minio.url}")
    private String url;

    @Value("${minio.access.key}")
    private String accessKey;

    @Value("${minio.secret.key}")
    private String secretKey;

    @Value("${minio.region:}")
    private String region;

    @Bean
    public MinioClient minioClient() {
        String trimmedUrl = url.trim().replaceAll("/+$", "");
        HttpUrl parsed = HttpUrl.parse(trimmedUrl);
        boolean hasBasePath = parsed != null && !parsed.encodedPath().isEmpty() && !"/".equals(parsed.encodedPath());

        String endpointForBuilder = hasBasePath
                ? parsed.newBuilder().encodedPath("/").query(null).fragment(null).build().toString()
                : trimmedUrl;

        MinioClient.Builder builder = MinioClient.builder()
                .endpoint(endpointForBuilder)
                .credentials(accessKey, secretKey);
        if (region != null && !region.isBlank()) {
            builder.region(region.trim());
        }

        MinioClient client = builder.build();
        if (hasBasePath) {
            applyBasePath(client, parsed);
        }
        return client;
    }

    /**
     * O MinioClient 8.5.7 rejeita caminhos no endpoint (ex.: /storage/v1/s3 do Supabase Storage),
     * mas S3Base.buildUrl acrescenta bucket/objeto sobre baseUrl antes da assinatura SigV4.
     */
    private void applyBasePath(MinioClient client, HttpUrl baseUrlWithPath) {
        try {
            Field asyncField = MinioClient.class.getDeclaredField("asyncClient");
            asyncField.setAccessible(true);
            Object asyncClient = asyncField.get(client);

            Field baseUrlField = S3Base.class.getDeclaredField("baseUrl");
            baseUrlField.setAccessible(true);
            baseUrlField.set(asyncClient, baseUrlWithPath);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Falha ao configurar path base no cliente S3/MinIO.", e);
        }
    }
}