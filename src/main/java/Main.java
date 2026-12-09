import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.core.JsonValue;
import com.openai.models.FunctionDefinition;
import com.openai.models.FunctionParameters;
import com.openai.models.chat.completions.ChatCompletion;
import com.openai.models.chat.completions.ChatCompletionCreateParams;
import com.openai.models.chat.completions.ChatCompletionMessageToolCall;
import com.openai.models.chat.completions.ChatCompletionTool;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class Main {
    public static void main(String[] args) {
        if (args.length < 2 || !"-p".equals(args[0])) {
            System.err.println("Usage: program -p <prompt>");
            System.exit(1);
        }

        String prompt = args[1];

        // CodeCrafters sets OPENROUTER_API_KEY and OPENROUTER_BASE_URL when it runs your tests.
        // To run your program locally, set OPENROUTER_API_KEY to your own OpenRouter key.
        String apiKey = System.getenv("OPENROUTER_API_KEY");
        String baseUrl = System.getenv("OPENROUTER_BASE_URL");
        if (baseUrl == null || baseUrl.isEmpty()) {
            baseUrl = "https://openrouter.ai/api/v1";
        }

        // CodeCrafters sets OPENROUTER_MODEL to anthropic/claude-haiku-4.5 when it runs your tests. Locally, you can set it to any model.
        String model = System.getenv("OPENROUTER_MODEL");
        if (model == null || model.isEmpty()) {
            model = "anthropic/claude-haiku-4.5";
//            model = "meta/muse-ember-1.1:free";
        }

        if (apiKey == null || apiKey.isEmpty()) {
            throw new RuntimeException(
                    "OPENROUTER_API_KEY is not set. CodeCrafters sets it when you run `codecrafters test` or `codecrafters submit`. To run your program directly, set it to your own OpenRouter key.");
        }

        OpenAIClient client = OpenAIOkHttpClient.builder()
                .apiKey(apiKey)
                .baseUrl(baseUrl)
                .build();

        Map<String, JsonValue> additionalProperties = Map.of(
                "type", JsonValue.from("object"),
                "properties", JsonValue.from(Map.of(
                        "file_path", Map.of(
                                "type", "string",
                                "description", "The path to the file to read"
                        )
                )),
                "required", JsonValue.from(List.of("file_path"))
        );


        FunctionParameters functionParameters = FunctionParameters.builder()
                .additionalProperties(additionalProperties)
                .build();

        FunctionDefinition functionDefinition = FunctionDefinition.builder()
                .name("read")
                .description("Read and return the contents of a file")
                .parameters(functionParameters)
                .build();

        ChatCompletionTool chatCompletionTool = ChatCompletionTool.builder()
                .function(functionDefinition)
                .build();

        ChatCompletion response = client.chat().completions().create(
                ChatCompletionCreateParams.builder()
                        .model(model)
                        .addUserMessage(prompt)
                        .addTool(chatCompletionTool)
                        .build()
        );

        if (response.choices().isEmpty()) {
            throw new RuntimeException("no choices in response");
        }

        if (response.choices().get(0).message().toolCalls() == null || response.choices().get(0).message().toolCalls().isEmpty()) {
            System.out.println(response.choices().get(0).message().content().orElse(""));
            return;
        }

        List<ChatCompletionMessageToolCall> toolCalls = response.choices().get(0).message().toolCalls().get();

        ChatCompletionMessageToolCall.Function functionField = toolCalls.get(0).function();

        String functionName = functionField.name();
        String functionArguments = functionField.arguments();
        ObjectMapper objectMapper = new ObjectMapper();

        JsonNode objectNode;
        try {
            objectNode = objectMapper.readTree(functionArguments);
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }

        if (functionName == null || !functionName.equals("read")) {
            throw new RuntimeException("Unexpected function name: " + functionName);
        }
        String filePath = objectNode.get("file_path").asText();

        String fileContents;
        try {
            fileContents = Files.readString(Path.of(filePath));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        System.out.println(fileContents);


        // You can use print statements as follows for debugging, they'll be visible when running tests.
        System.err.println("Logs from your program will appear here!");

        // TODO: Uncomment the line below to pass the first stage
         System.out.print(response.choices().get(0).message().content().orElse(""));
    }
}
