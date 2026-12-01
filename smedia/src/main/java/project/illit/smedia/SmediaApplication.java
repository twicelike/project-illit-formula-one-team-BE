package project.illit.smedia;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class SmediaApplication {

	public static void main(String[] args) {
		SpringApplication.run(SmediaApplication.class, args);
	}

}
