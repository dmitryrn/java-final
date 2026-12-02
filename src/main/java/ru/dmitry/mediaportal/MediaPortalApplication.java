package ru.dmitry.mediaportal;

import ru.dmitry.adminbootstrap.AdminBootstrap;
import ru.dmitry.mediaportal.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.builder.SpringApplicationBuilder;

import java.util.Arrays;

@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class MediaPortalApplication {

	public static void main(String[] args) {
		if (Arrays.asList(args).contains("--create-admin")) {
			try (var context = new SpringApplicationBuilder(AdminBootstrap.class)
					.web(WebApplicationType.NONE)
					.run(args)) {
				// ApplicationRunner creates the administrator before the context is closed.
			}
		} else {
			SpringApplication.run(MediaPortalApplication.class, args);
		}
	}

}
