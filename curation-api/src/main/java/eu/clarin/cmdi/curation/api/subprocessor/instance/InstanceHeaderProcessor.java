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

import java.util.List;
import java.util.Map;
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

    private static final Pattern profileIdPattern = Pattern.compile(".*(clarin.eu:cr1:p_[0-9]+).*");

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

        if (facetValuesMap.containsKey("curation_mdProfile") && !facetValuesMap.get("curation_mdProfile").isEmpty()
                        && (matcher = profileIdPattern.matcher(facetValuesMap.get("curation_mdProfile").getFirst().getValue())).matches())
        {
            instanceReport.instanceHeaderReport.profileIDmdProfile = matcher.group(1);
        }

        instanceReport.instanceHeaderReport.profileIDschemaLocation = extractProfileId(facetValuesMap, "curation_schemaLocation");

        if (instanceReport.instanceHeaderReport.profileIDschemaLocation == null) {

            instanceReport.instanceHeaderReport.profileIDschemaLocation = extractProfileId(facetValuesMap, "curation_noNamespaceSchemaLocation");
        }

        if(instanceReport.instanceHeaderReport.profileIDmdProfile == null) {
            if(instanceReport.instanceHeaderReport.profileIDschemaLocation == null) {
                log.debug("Unable to process file '" + instance.getPath() + "', since no profileId available");
                instanceReport.details.add(new Detail(Severity.FATAL, "header", "Unable to process file '" + instance.getPath().getFileName() + "', since profile ID neither in element mdProfile nor last token of attribute schemaLocation/noNamespaceSchemaLocation"));
                instanceReport.isProcessable = false;

                return;
            }
            else {
                instanceReport.details.add(new Detail(Severity.ERROR, "header", "The element CMD/Header/MdProfile doesn't provide a valid profile ID"));
                instanceReport.instanceHeaderReport.schemaLocation = crConfig.getRestApi() + "/" + instanceReport.instanceHeaderReport.profileIDschemaLocation + "/xsd";
                instanceReport.instanceHeaderReport.score++; //for valid profile ID from attribute schemaLocation/noNamespaceSchemaLocation
            }
        }
        else {
            instanceReport.instanceHeaderReport.schemaLocation = crConfig.getRestApi() + "/" + instanceReport.instanceHeaderReport.profileIDmdProfile + "/xsd";
            instanceReport.instanceHeaderReport.score++; //for valid profile ID from element CMD/Header/MdProfile

            if(instanceReport.instanceHeaderReport.profileIDschemaLocation == null) {
                instanceReport.details.add(new Detail(Severity.ERROR, "header", "Neither the attribute schemaLocation nor noNamespaceSchemaLocation provide a valid profile ID"));
            }
            else {
                instanceReport.instanceHeaderReport.schemaLocation = crConfig.getRestApi() + "/" + instanceReport.instanceHeaderReport.profileIDschemaLocation + "/xsd";
                instanceReport.instanceHeaderReport.score++; //for valid profile ID from attribute schemaLocation/noNamespaceSchemaLocation

                if(!instanceReport.instanceHeaderReport.profileIDmdProfile.equals(instanceReport.instanceHeaderReport.profileIDschemaLocation)) {
                    instanceReport.details.add(new Detail(Severity.ERROR, "header", "The profile ID from CMD/Header/MdProfile: " + instanceReport.instanceHeaderReport.profileIDmdProfile
                            + " and from schemaLocation/noNamespaceSchemaLocation: " + instanceReport.instanceHeaderReport.profileIDschemaLocation + " must match!"));
                }
            }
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

        // getting the profile report
        CMDProfileReport profileReport = curationModule.processCMDProfile(instanceReport.instanceHeaderReport.schemaLocation);

        instanceReport.profileHeaderReport = profileReport.headerReport;
        // adding profile score from profile to profile score in instance
        instanceReport.profileScore = profileReport.score;
        // adding profile score from profile to instance score
        instanceReport.instanceScore += profileReport.score;
        // adding score of instance header report to instance score
        instanceReport.instanceScore += instanceReport.instanceHeaderReport.score;
    }

    private String extractProfileId(Map<String, List<ValueSet>> facetValuesMap, String attributeName){

        if (facetValuesMap.containsKey(attributeName) && !facetValuesMap.get(attributeName).isEmpty()) {

            String[] schemaLocationArray = facetValuesMap.get(attributeName).getFirst().getValue().split(" ");

            return IntStream.rangeClosed(1, schemaLocationArray.length)
                    .mapToObj(i -> profileIdPattern.matcher(schemaLocationArray[schemaLocationArray.length - i]))
                    .filter(Matcher::matches)
                    .map(matcher -> matcher.group(1))
                    .findFirst()
                    .orElse(null);
        }

        return null;
    }
}
