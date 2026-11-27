package main;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.databind.node.ArrayNode;
import engine.IngestionService;
import engine.QueryService;
import engine.SimulationClock;
import fileio.CommandInput;
import fileio.InputLoader;
import model.TemplateLoader;
import repository.MarketDataRepository;
import validation.StreamValidators;

import java.io.File;
import java.io.IOException;

/**
 * The entry point to this homework. It runs the checker that tests your implementation.
 */
public final class Main {

    private Main() {
    }

    private static final ObjectMapper MAPPER = new ObjectMapper();
    public static final ObjectWriter WRITER = MAPPER.writer().withDefaultPrettyPrinter();

    /**
     * @param inputPath input file path
     * @param outputPath output file path
     * @throws IOException when files cannot be loaded.
     */
    public static void action(final String inputPath,
                              final String outputPath) throws IOException {

        InputLoader inputLoader = new InputLoader(inputPath);
        ArrayNode output = MAPPER.createArrayNode();

        TemplateLoader templateLoader = new TemplateLoader(MAPPER);
        MarketDataRepository repository = new MarketDataRepository(templateLoader);
        SimulationClock clock = new SimulationClock();
        StreamValidators validators = new StreamValidators();
        IngestionService ingestionService =
                new IngestionService(clock, repository, validators, MAPPER);
        QueryService queryService = new QueryService(repository, MAPPER);

        for (CommandInput command : inputLoader.getCommands()) {
            if ("get".equals(command.getCommand())) {
                queryService.handleGet(command, output);
            } else {
                ingestionService.handleCommand(command, output);
            }
        }

        File outputFile = new File(outputPath);
        if (outputFile.getParentFile() != null) {
            outputFile.getParentFile().mkdirs();
        }
        WRITER.writeValue(outputFile, output);
    }
}
