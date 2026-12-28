package ac.voidac.manager;

import ac.voidac.checks.type.PacketCheck;
import ac.voidac.checks.type.SendsHandled;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class SendRoutesTest {
    private static final Path SOURCES = Path.of("src/main/java");
    private static final Pattern HANDLER = Pattern.compile("@SendsHandled\\([^)]*\\)\\s+public void onPacketSend\\(.*?\\n    }", Pattern.DOTALL);
    private static final Pattern TYPE = Pattern.compile("getPacketType\\(\\) [!=]= PacketType\\.Play\\.Server\\.(\\w+)");
    private static final Pattern TYPE_READ = Pattern.compile("getPacketType\\(\\)");

    private abstract static class KeepAlive implements PacketCheck {
        @Override
        @SendsHandled(PacketType.Play.Server.KEEP_ALIVE)
        public void onPacketSend(PacketSendEvent event) {
        }
    }

    private abstract static class Undeclared extends KeepAlive {
        @Override
        public void onPacketSend(PacketSendEvent event) {
        }
    }

    private abstract static class Inherited extends KeepAlive {
    }

    @Test
    void undeclaredOverridesHandleEverything() {
        assertEquals(EnumSet.allOf(PacketType.Play.Server.class), SendRoutes.handledTypes(Undeclared.class));
    }

    @Test
    void declarationsAreInherited() {
        assertEquals(Set.of(PacketType.Play.Server.KEEP_ALIVE), SendRoutes.handledTypes(Inherited.class));
    }

    @Test
    void unknownTypesReachEveryListenerInOrder() {
        PacketCheck first = proxy();
        PacketCheck second = proxy();
        SendRoutes routes = new SendRoutes(List.of(first, second));
        assertArrayEquals(new PacketCheck[]{first, second}, routes.listenersFor(PacketType.Login.Server.DISCONNECT));
        assertArrayEquals(new PacketCheck[]{first, second}, routes.listenersFor(PacketType.Play.Server.KEEP_ALIVE));
    }

    @Test
    void declarationsMatchTheTypesReadByEachHandler() throws Exception {
        int handlers = 0;
        for (Path source : sources()) {
            Matcher handler = HANDLER.matcher(Files.readString(source).replace("\r", ""));
            if (!handler.find()) continue;

            Set<PacketType.Play.Server> read = EnumSet.noneOf(PacketType.Play.Server.class);
            TYPE.matcher(handler.group()).results().forEach(type -> read.add(PacketType.Play.Server.valueOf(type.group(1))));
            assertEquals(TYPE_READ.matcher(handler.group()).results().count(), TYPE.matcher(handler.group()).results().count(), source.toString());

            String name = SOURCES.relativize(source).toString().replace(".java", "").replace('/', '.').replace('\\', '.');
            assertEquals(read, SendRoutes.handledTypes(Class.forName(name, false, getClass().getClassLoader())), name);
            handlers++;
        }
        assertEquals(16, handlers);
    }

    private static List<Path> sources() throws IOException {
        try (Stream<Path> files = Files.walk(SOURCES)) {
            return files.filter(file -> file.toString().endsWith(".java")).toList();
        }
    }

    private static PacketCheck proxy() {
        return (PacketCheck) Proxy.newProxyInstance(SendRoutesTest.class.getClassLoader(), new Class<?>[]{PacketCheck.class},
                (instance, method, args) -> method.getName().equals("equals") ? instance == args[0] : null);
    }
}
