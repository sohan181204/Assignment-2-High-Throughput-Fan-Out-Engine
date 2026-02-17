package com.example.fanout.config;

import org.yaml.snakeyaml.Yaml;

import java.io.FileInputStream;
import java.io.InputStream;

public class ConfigLoader {

    public static AppConfig load() {
        Yaml yaml = new Yaml();
        
        // Check for custom config path via system property
        String configPath = System.getProperty("config.path");
        InputStream in;
        
        if (configPath != null && !configPath.isEmpty()) {
            try {
                in = new FileInputStream(configPath);
            } catch (Exception e) {
                throw new RuntimeException("Failed to load config from: " + configPath, e);
            }
        } else {
            in = ConfigLoader.class
                    .getClassLoader()
                    .getResourceAsStream("application.yaml");
        }
        
        return yaml.loadAs(in, AppConfig.class);
    }
}

