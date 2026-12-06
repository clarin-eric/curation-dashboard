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

        String profileId = null;
        Matcher matcher;

        if (facetValuesMap.containsKey("curation_mdProfile") && !facetValuesMap.get("curation_mdProfile").isEmpty()) {
            instanceReport.instanceHeaderReport.mdProfile = facetValuesMap.get("curation_mdProfile").getFirst().getValue();

            if ((matcher = profileIdPattern.matcher(instanceReport.instanceHeaderReport.mdProfile)).matches()) {
                profileId = matcher.group(1);

                instanceReport.instanceHeaderReport.score++; // valid profileId in element mdProfile
            }
            else {

                instanceReport.details.add(new Detail(Severity.ERROR, "header", "The value if element CMD/Header/MdProfile: " + instanceReport.instanceHeaderReport.mdProfile
                        + " is NOT a valid profile ID"));
            }
        }


        if (facetValuesMap.containsKey("curation_schemaLocation") && !facetValuesMap.get("curation_schemaLocation").isEmpty()) {

            String[] schemaLocationArray = facetValuesMap.get("curation_schemaLocation").getFirst().getValue().split(" ");

            if ((matcher = profileIdPattern.matcher(schemaLocationArray[schemaLocationArray.length - 1])).matches()) {

                instanceReport.instanceHeaderReport.score++;
                if (profileId == null) {
                    profileId = matcher.group(1);
                }
                else if (!profileId.equals(matcher.group(1))) {

                    instanceReport.details.add(new Detail(Severity.ERROR, "header", "ProfileId from CMD/Header/MdProfile: " + profileId
                            + " and from schemaLocation: " + matcher.group(1) + " must match!"));
                }
            }
            else if (facetValuesMap.containsKey("curation_noNamespaceSchemaLocation") && !facetValuesMap.get("curation_noNamespaceSchemaLocation").isEmpty()) {

                schemaLocationArray = facetValuesMap.get("curation_noNamespaceSchemaLocation").getFirst().getValue().split(" ");

                if ((matcher = profileIdPattern.matcher(schemaLocationArray[schemaLocationArray.length - 1])).matches()) {

                    instanceReport.instanceHeaderReport.score++;
                    if (profileId == null) {
                        profileId = matcher.group(1);
                    }
                    else if (!profileId.equals(matcher.group(1))) {

                        instanceReport.details.add(new Detail(Severity.ERROR, "header", "ProfileId from CMD/Header/MdProfile: " + profileId
                                + " and from noNamespaceCchemaLocation: " + matcher.group(1) + " must match!"));
                    }
                }
            }
        }

        if (profileId == null) { //we can't process the file without a valid profile ID

            log.debug("Unable to process file '" + instance.getPath() + "', since no profileId available");
            instanceReport.details.add(new Detail(Severity.FATAL, "header", "Unable to process file '" + instance.getPath().getFileName() + "', since profile ID neither in element mdProfile nor last token of attribute schemaLocation/noNamespaceSchemaLocation"));
            instanceReport.isProcessable = false;

            return;
        }
        // setting the schema location
        instanceReport.instanceHeaderReport.schemaLocation = crConfig.getRestApi() + "/" + profileId + "/xsd";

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
}
