local DEMO_PIN = "1234"
local MAX_DIGITS = 6

local evt = yantra.event or "tick"
local entered = yantra.state.get("entered")
if not entered then
  entered = ""
end

local status = yantra.state.get("status")
if not status or status == "" then
  status = "Enter PIN (1234)"
end

local stateDirty = false

if evt == "clear" then
  entered = ""
  status = "Cleared - enter PIN"
  stateDirty = true
elseif evt == "submit" then
  if entered == DEMO_PIN then
    entered = ""
    status = "Unlocked"
    stateDirty = true
    yantra.state.set("entered", entered)
    yantra.state.set("status", status)
    yantra.ui.setState({
      pinDisplay = "OK",
      statusText = status
    })
    yantra.lock.unlock()
    return
  else
    entered = ""
    status = "Invalid PIN - try 1234"
    stateDirty = true
  end
else
  local digit = string.match(evt, "^digit_(%d)$")
  if digit then
    if string.len(entered) < MAX_DIGITS then
      entered = entered .. digit
      status = "Enter PIN & press OK"
      stateDirty = true
    else
      status = "Max length reached"
      stateDirty = true
    end
  end
end

if stateDirty then
  yantra.state.set("entered", entered)
  yantra.state.set("status", status)
end

local mask = "_ _ _ _"
if string.len(entered) > 0 then
  mask = string.gsub(string.rep("* ", string.len(entered)), " $", "")
end

yantra.ui.setState({
  pinDisplay = mask,
  statusText = status
})
