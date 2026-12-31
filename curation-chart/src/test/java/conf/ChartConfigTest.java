package conf;

import eu.clarin.cmdi.curation.chart.conf.ChartConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;

import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
@EnableConfigurationProperties
@EnableAutoConfiguration
@ComponentScan
@Import(ChartConfigTest.TestConfig.class)
public class ChartConfigTest {

    @Autowired
    private ChartConfig chartConfig;


    @Test
    public void testChartConfig() {
        assertNotNull(chartConfig);
    }

    @Test
    public void testChartConfigProperties() {
        assertNotNull(chartConfig.getConfigs().containsKey("linkchecker"));

        assertNotNull(chartConfig.getConfigs().get("linkchecker"));
    }

    @SpringBootConfiguration
    @ComponentScan(basePackages = "eu.clarin.cmdi.curation")
    public static class TestConfig {

    }
}
