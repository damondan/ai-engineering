import asyncio

from mcp import ClientSession
from mcp.client.streamable_http import streamable_http_client


# Run this diagnostic to isolate MCP from the agent. Here the client chooses
# the tool and arguments directly. In main.py the model proposes both.
# 1. MCP SERVER ENDPOINT
# The address of our independently running shared MCP server.
MCP_URL = "http://127.0.0.1:8000/mcp"


# 2. ASYNCHRONOUS MCP CLIENT
# MCP communication involves network I/O.
# The SDK uses asynchronous programming to manage communication
# without blocking the event loop while waiting for responses.
async def main():

    # 3. TRANSPORT CONNECTION
    # Establish a Streamable HTTP connection to the MCP server.
    # The transport returns a tuple containing two communication
    # streams. Tuple unpacking assigns each stream to a variable.
    async with streamable_http_client(MCP_URL) as (
        read_stream,
        write_stream,
    ):

        # 4. MCP SESSION
        # ClientSession uses the two communication streams
        # to exchange MCP protocol messages with the server.
        #
        # read_stream: Receives messages from the server.
        # write_stream: Sends messages to the server.
        async with ClientSession(
            read_stream,
            write_stream,
        ) as session:

            # 5. PROTOCOL INITIALIZATION
            # Establish the MCP session and negotiate protocol
            # versions and supported capabilities.
            await session.initialize()

            # 6. DYNAMIC TOOL DISCOVERY
            # Request the available tool definitions from the server.
            # The client does not need to know their definitions
            # before establishing the connection.
            tools = await session.list_tools()

            for tool in tools.tools:
                print(f"Tool name: {tool.name}")
                print(f"Description: {tool.description}")
                print(f"Input schema: {tool.input_schema}")

            # 7. REMOTE TOOL EXECUTION
            # Request execution of the multiply function.
            # The function executes on the MCP server,
            # not inside this client application.
            result = await session.call_tool(
                name="multiply",
                arguments={"a": 13, "b": 0.65},
            )

            print(f"Tool result: {result}")


# 8. EVENT LOOP
# asyncio.run() starts the asynchronous event loop,
# executes main(), and closes the event loop when finished.
if __name__ == "__main__":
    asyncio.run(main())
