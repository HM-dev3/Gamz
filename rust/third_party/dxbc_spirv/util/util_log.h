#pragma once

#include <cstddef>
#include <cstdint>
#include <sstream>

namespace dxbc_spv::util {

                           
enum class LogLevel : uint32_t {
  eDebug  = 0u,
  eInfo   = 1u,
  eWarn   = 2u,
  eError  = 3u,
};


                                                          
                                           
class Logger {

public:

  Logger();

                                          
  virtual ~Logger();

                                           
  virtual void message(LogLevel severity, const char* message) = 0;

                                                          
                                         
  virtual LogLevel getMinimumSeverity() = 0;

                                  
  static LogLevel minSeverity();

                                       
  static void log(LogLevel severity, const char* message);

                                                        
  template<typename... Args>
  static void log(LogLevel severity, const Args&... args) {
    if (severity < minSeverity())
      return;

    std::stringstream msg;
    ((msg << args), ...);

    log(severity, msg.str().c_str());
  }

                                               
  template<typename... Args>
  static void err(const Args&... args) {
    log(LogLevel::eError, args...);
  }

  template<typename... Args>
  static void warn(const Args&... args) {
    log(LogLevel::eWarn, args...);
  }

  template<typename... Args>
  static void info(const Args&... args) {
    log(LogLevel::eInfo, args...);
  }

  template<typename... Args>
  static void debug(const Args&... args) {
    log(LogLevel::eDebug, args...);
  }

private:

  static thread_local Logger* s_logger;

};

std::ostream& operator << (std::ostream& os, LogLevel severity);

}

namespace dxbc_spv {
  using util::Logger;
  using util::LogLevel;
}
