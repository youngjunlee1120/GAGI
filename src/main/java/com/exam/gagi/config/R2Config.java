package com.exam.gagi.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.amazonaws.auth.AWSCredentials;
import com.amazonaws.auth.AWSStaticCredentialsProvider;
import com.amazonaws.auth.BasicAWSCredentials;
import com.amazonaws.client.builder.AwsClientBuilder;
import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.AmazonS3ClientBuilder;

@Configuration
public class R2Config {
	// cloudflare R2
	private final String ENDPOINT = "https://0d6fd673672735b49fd7ccb44e421c6c.r2.cloudflarestorage.com";
	private final String REGION = "auto";

	@Bean
	public AmazonS3 amazonS3() {
		String accessKey = System.getenv("CLOUDFLARE_ACCESS_KEY");
		String secretKey = System.getenv("CLOUDFLARE_SECRET_KEY");

		AWSCredentials credentials = new BasicAWSCredentials(accessKey, secretKey);

		return AmazonS3ClientBuilder.standard()
				.withEndpointConfiguration(new AwsClientBuilder.EndpointConfiguration(ENDPOINT, REGION))
				.withCredentials(new AWSStaticCredentialsProvider(credentials)).build();
	}
}
