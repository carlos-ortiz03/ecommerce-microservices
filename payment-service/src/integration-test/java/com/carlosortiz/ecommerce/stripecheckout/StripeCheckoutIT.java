package com.carlosortiz.ecommerce.stripecheckout;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectClasspathResource;
import org.junit.platform.suite.api.Suite;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;

// Keep this outside the payment package: each Cucumber suite can have only one Spring configuration in its glue
@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("stripe")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "com.carlosortiz.ecommerce.stripecheckout")
class StripeCheckoutIT {
}
