package eu.clarin.cmdi.curation.api.subprocessor.instance;

import eu.clarin.cmdi.curation.api.CurationModule;
import eu.clarin.cmdi.curation.api.entity.CMDInstance;
import eu.clarin.cmdi.curation.api.report.Detail;
import eu.clarin.cmdi.curation.api.report.Detail.Severity;
import eu.clarin.cmdi.curation.api.report.instance.CMDInstanceReport;
import eu.clarin.cmdi.curation.api.report.instance.sec.InstanceHeaderReport;
import eu.clarin.cmdi.curation.api.report.profile.CMDProfileReport;
import eu.clarin.cmdi.curation.api.subprocessor.AbstractSubprocessor;
import eu.clarin.cmdi.curation.cr.conf.CRConfig;
import eu.clarin.cmdi.vlo.importer.processor.ValueSet;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/**
 * The type Instance header processor.
 */
@Slf4j
@Component
public class InstanceHeaderProcessor extends AbstractSubprocessor<CMDInstance, CMDInstanceReport> {
    /**
     * The Conf.
     */

    private static final Pattern schemaLocationPattern = Pattern.compile("http(s)?://catalog.clarin.eu/ds/ComponentRegistry/rest/registry/1.x/profiles/clarin\\.eu:cr1:p_[0-9]+/xsd");
    private static final Pattern namespacePattern = Pattern.compile("http(s)?://www.clarin.eu/cmd/1/profiles/clarin\\.eu:cr1:p_[0-9]+");
    private static final Pattern profileIdPattern = Pattern.compile("clarin\\.eu:cr1:p_[0-9]+");

    private final CRConfig crConfig;

    private final CurationModule curationModule;

    public InstanceHeaderProcessor(CRConfig crConfig, CurationModule curationModule) {

        this.crConfig = crConfig;

        this.curationModule = curationModule;
    }

    /**
     * Process.
     *
     * @param instance       the instance
     * @param instanceReport the instance report
     */
    @Override
    public void process(CMDInstance instance, CMDInstanceReport instanceReport) {

        if (instance.getCmdiData().isEmpty()) {

            log.debug("can't create CMDData object from file '{}'", instance.getPath());
            instanceReport.details
                    .add(new Detail(Severity.FATAL, "file", "can't parse file '" + instance.getPath().getFileName() + "'"));
            instanceReport.isProcessable = false;

            return;
        }

        instanceReport.instanceHeaderReport = new InstanceHeaderReport();

        Map<String, List<ValueSet>> facetValuesMap = instance.getCmdiData().get().getDocument();

        Matcher matcher;

        Set<String> foundProfileIds = new HashSet<>();

        // we extract schemaLocation and namespace from curation_schemaLocation facet
        if (facetValuesMap.containsKey("curation_schemaLocation") && !facetValuesMap.get("curation_schemaLocation").isEmpty()) {
            if ((matcher = schemaLocationPattern.matcher(facetValuesMap.get("curation_schemaLocation").getFirst().getValue())).find()) {

                instanceReport.instanceHeaderReport.schemaLocation = matcher.group();
                instanceReport.instanceHeaderReport.score++;
            }
            else{
                instanceReport.details.add(new Detail(Severity.WARNING, "header", "no valid schemaLocation from component registry set"));
            }

            if ((matcher = namespacePattern.matcher(facetValuesMap.get("curation_schemaLocation").getFirst().getValue())).find()) {

                instanceReport.instanceHeaderReport.namespace = matcher.group();
                instanceReport.instanceHeaderReport.score++;
            }
            else{

                instanceReport.details.add(new Detail(Severity.WARNING, "header", "no valid namespace set"));
            }
            // saving all profile ids to identify uniqueness
            matcher = profileIdPattern.matcher(facetValuesMap.get("curation_schemaLocation").getFirst().getValue());
            while(matcher.find()){

                foundProfileIds.add(matcher.group());
            }
        }

        if (facetValuesMap.containsKey("curation_mdProfile") && !facetValuesMap.get("curation_mdProfile").isEmpty()
                        && (matcher = profileIdPattern.matcher(facetValuesMap.get("curation_mdProfile").getFirst().getValue())).find()) {

            instanceReport.instanceHeaderReport.mdProfileId = matcher.group();
            instanceReport.instanceHeaderReport.score++;

            foundProfileIds.add(instanceReport.instanceHeaderReport.mdProfileId);
        }
        else {

            instanceReport.details.add(new Detail(Severity.WARNING, "header", "no valid MDProfile set"));
        }

        switch (foundProfileIds.size()){
            case 0:
                log.debug("Unable to process file '" + instance.getPath() + "', since no profileId available");
                instanceReport.details.add(new Detail(Severity.FATAL, "header", "Unable to process file '" + instance.getPath().getFileName() + "', since profile ID neither in element mdProfile nor last token of attribute schemaLocation/noNamespaceSchemaLocation"));
                instanceReport.isProcessable = false;

                return;
            case 1:
                break;
            // penalty if more than one distinct profile ID
            default:
                instanceReport.instanceHeaderReport.score-=2;
                instanceReport.details.add(new Detail(Severity.ERROR, "header", "more than one distinct profile ID in header"));
                break;

        }

        if (facetValuesMap.containsKey("collection") && !facetValuesMap.get("collection").isEmpty()) {

            instanceReport.instanceHeaderReport.mdCollectionDisplayName = facetValuesMap.get("collection").getFirst().getValue();
            instanceReport.instanceHeaderReport.score++;
        }
        else {
            instanceReport.details.add(new Detail(Severity.WARNING, "header", "Value for CMD/Header/MdCollectionDisplayName is missing"));
        }

        if (facetValuesMap.containsKey("_selfLink") && !facetValuesMap.get("_selfLink").isEmpty()) {

            instanceReport.instanceHeaderReport.mdSelfLink = facetValuesMap.get("_selfLink").getFirst().getValue();
            instanceReport.instanceHeaderReport.score++;
        }
        else {
            instanceReport.details.add(new Detail(Severity.WARNING, "header", "Value for CMD/Header/MdSelfLink is missing"));
        }

        // if the VLO could NOT extract a profile ID, we can't process the instance
        if(instance.getCmdiData().get().getProfileId() == null){
            log.debug("Unable to process " + instance.getPath() + ", both schema and profile are not specified or invalid");
            instanceReport.details.add(new Detail(Severity.FATAL, "header", "Unable to process " + instance.getPath().getFileName() + ", both schema and profile are not specified"));
            instanceReport.isProcessable = false;
        }

        // getting the profile report
        CMDProfileReport profileReport = curationModule.processCMDProfile(crConfig.getRestApi() + "/" + instance.getCmdiData().get().getProfileId() + "/xsd");

        instanceReport.profileHeaderReport = profileReport.headerReport;
        // adding profile score from profile to profile score in instance
        instanceReport.profileScore = profileReport.score;
        // adding profile score from profile to instance score
        instanceReport.instanceScore += profileReport.score;
        // adding score of instance header report to instance score
        instanceReport.instanceScore += instanceReport.instanceHeaderReport.score;
    }
}
