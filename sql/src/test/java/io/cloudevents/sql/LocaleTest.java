package io.cloudevents.sql;

import io.cloudevents.core.test.Data;
import io.cloudevents.sql.impl.functions.InfallibleOneArgumentFunction;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static io.cloudevents.sql.asserts.MyAssertions.assertThat;

public class LocaleTest {

    @Test
    void namesAndCaseFunctionsDoNotDependOnTurkishLocale() {
        Locale defaultLocale = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        try {
            assertThat(Parser.parseDefault("EXISTS ID").evaluate(Data.V1_MIN))
                .isNotFailed()
                .asBoolean()
                .isTrue();
            assertThat(Parser.parseDefault("int('1')").evaluate(Data.V1_MIN))
                .isNotFailed()
                .asInteger()
                .isEqualTo(1);
            assertThat(Parser.parseDefault("UPPER('id')").evaluate(Data.V1_MIN))
                .isNotFailed()
                .asString()
                .isEqualTo("ID");
            assertThat(Parser.parseDefault("LOWER('ID')").evaluate(Data.V1_MIN))
                .isNotFailed()
                .asString()
                .isEqualTo("id");

            EvaluationRuntime runtime = EvaluationRuntime.builder()
                .addFunction(new InfallibleOneArgumentFunction<>(
                    "is_id",
                    String.class,
                    Boolean.class,
                    s -> s.equals(Data.ID)
                ))
                .build();
            assertThat(Parser.parseDefault("IS_ID(id)").evaluate(runtime, Data.V1_MIN))
                .isNotFailed()
                .asBoolean()
                .isTrue();
        } finally {
            Locale.setDefault(defaultLocale);
        }
    }
}
