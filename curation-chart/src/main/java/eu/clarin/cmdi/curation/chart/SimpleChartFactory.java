package eu.clarin.cmdi.curation.chart;

/**
 * The interface Simple chart factory.
 */
public interface SimpleChartFactory {

    /**
     * Create stacked area chart stacked area chart.
     *
     * @return an instance of StackedAreaChart
     */
    public StackedAreaChart createStackedAreaChart(String chartName);

    public LineChart createLineChart(String chartName);
}
