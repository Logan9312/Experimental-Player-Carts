# Experimental Player Carts

A server-side Fabric mod for Minecraft 26.4.x that gives your minecart experimental
physics while you ride it. Name a regular cart `#fast` in an anvil to give it
the same physics whether empty or occupied. Other empty carts and mob carts
keep vanilla mechanics.

```mcfunction
/gamerule minecraft:max_minecart_speed 24
```

That sets the limit to 24 blocks per second; the default is 8.

It only loads on dedicated servers, not in singleplayer or LAN worlds. Players
don't need to install anything.

Build and run the tests with Java 25: `./gradlew build`.

## Author Note
I made this mod to solve a problem with our private server. We wanted to do a railworld style playthrough where people use trains to travel, but it's not feasible unless minecart experiments are on. We originally had the experiment on but it broke some farms and mechanics. This is the best of both worlds. With that in mind I'll be updating the mod for my own personal use but I wanted to publish it in case anyone wants to use it as well. If anyone finds bugs or suggestions feel free to add them in the issue tracker.
