package com.jobqueue.backend;

import com.jobqueue.backend.service.ReaperService;
import com.jobqueue.backend.service.WorkerPoolService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class BackendApplication {

    private static final int INITIAL_WORKERS = 4;

    public static void main(String[] args) {
        SpringApplication.run(BackendApplication.class, args);
    }

    @Bean
    CommandLineRunner startWorkers(WorkerPoolService workerPoolService, ReaperService reaperService) {
        return args -> {
            workerPoolService.scaleUp(INITIAL_WORKERS);
            System.out.println("Spawned " + INITIAL_WORKERS + " workers, reaper + supervisor running via @Scheduled");
        };
    }
}
