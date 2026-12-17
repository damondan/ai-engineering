from mcp.server.mcpserver import MCPServer


# 1. MCP SERVER INITIALIZATION
# Create an MCP server instance using the official MCP SDK.
# The SDK handles the underlying protocol, tool registration,
# request processing and response serialization.
mcp = MCPServer(
    name="engine-calculator",
    instructions="Provides mathematical calculation tools.",
)


# 2. MCP TOOL REGISTRATION
# The @mcp.tool() decorator registers this Python function
# as a tool that external MCP clients can discover and execute.
#
# The function's name, type annotations and docstring are
# used to generate its tool definition and argument schema.
@mcp.tool()
def multiply(a: float, b: float) -> float:
    """Multiply two numbers and return the result."""
    return a * b


# 3. SERVER EXECUTION
# Start the server only when this file is executed directly.
if __name__ == "__main__":

    # Streamable HTTP allows independent MCP clients,
    # including our Python and Java applications, to
    # communicate with this server over HTTP.
    mcp.run(
        transport="streamable-http",
        host="127.0.0.1",
        port=8000,
    )