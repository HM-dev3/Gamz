#pragma once

#include <array>

#include "../util/util_byte_stream.h"
#include "../util/util_fourcc.h"
#include "../util/util_md5.h"
#include "../util/util_small_vector.h"

namespace dxbc_spv::dxbc {

class Builder;
class Signature;

                                    
struct FileHeader {
                     
  util::FourCC magic = util::FourCC("DXBC");
                  
  util::md5::Digest hash = { };
                
  uint32_t version = 1u;
                                 
  uint32_t fileSize = 0u;
                        
  uint32_t chunkCount = 0u;
};


                           
struct ChunkHeader {
  ChunkHeader() = default;

  explicit ChunkHeader(util::ByteReader& reader);

                        
  util::FourCC tag = { };
                            
  uint32_t size = 0u;

                                          
  bool write(util::ByteWriter& writer) const;

                                             
  explicit operator bool () const {
    return tag != util::FourCC();
  }
};


                  
struct ChunkEntry {
                        
  util::FourCC tag = { };
                                       
  uint32_t offset = 0u;
  uint32_t size = 0u;
};


                                      
class Container {

public:

  explicit Container(const void* data, size_t size)
  : Container(util::ByteReader(data, size)) { }

  explicit Container(util::ByteReader reader);

                                                             
                                                                
  util::ByteReader findChunk(util::FourCC tag) const;

                                    
  util::ByteReader getInputSignatureChunk() const;

                                     
  util::ByteReader getOutputSignatureChunk() const;

                                             
  util::ByteReader getPatchConstantSignatureChunk() const;

                                
  util::ByteReader getCodeChunk() const;

                              
  util::ByteReader getInterfaceChunk() const;

                                                
  bool validateHash() const;

                                          
  util::md5::Digest getHash() const {
    return m_header.hash;
  }

  static bool checkFourCC(util::ByteReader reader);

                                                          
                       
  explicit operator bool () const {
    return bool(m_reader);
  }

private:

  util::ByteReader  m_reader;
  FileHeader        m_header = { };

  util::small_vector<ChunkEntry, 16u> m_chunks;

  bool parseHeader();

  void resetOnError();

};


                                              
                                             
struct ContainerInfo {
                                      
  const Signature* inputSignature = nullptr;
                                                          
  const Signature* patchSignature = nullptr;
                                       
  const Signature* outputSignature = nullptr;
                                 
  const Builder* code = nullptr;
};


                                                                        
                                                                       
bool buildContainer(util::ByteWriter& writer, const ContainerInfo& info);

}
