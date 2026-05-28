package com.example.wsdemo.wsserver;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "wsdemo.server")
public class WsServerProperties {
    private String id;
    private int index;
    private int count = 3;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public int getIndex() { return index; }
    public void setIndex(int index) { this.index = index; }

    public int getCount() { return count; }
    public void setCount(int count) { this.count = count; }
}
